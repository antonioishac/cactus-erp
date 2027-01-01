package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.compras.client.AbaterDevolucaoClientRequest;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.dto.DevolucaoCompraRequest;
import br.com.cactusdigital.erp.compras.dto.DevolucaoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.DevolucaoCompra;
import br.com.cactusdigital.erp.compras.entity.DevolucaoCompraItem;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.compras.repository.DevolucaoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import br.com.cactusdigital.erp.compras.event.ContabilizacaoSolicitadaEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Devolução a fornecedor sem NF-e. Só depois que o contas a pagar existe (pedido recebido por completo, saldo
 * encerrado ou entrada por NF-e), para o abatimento não ser cobrado de novo. Saga: uma saída de estoque por item e,
 * por último, o abatimento no financeiro.
 */
@Service
@RequiredArgsConstructor
public class DevolucaoCompraService {

    private final DevolucaoCompraRepository repository;
    private final PedidoCompraService pedidoCompraService;
    private final ImportacaoNfeRepository importacaoRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final SagaOrchestrator sagaOrchestrator;
    private final SagaAuditoriaService sagaAuditoriaService;
    private final PlatformTransactionManager transactionManager;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<DevolucaoCompraResponse> listar(Long pedidoId) {
        pedidoCompraService.buscarEntidade(pedidoId);
        return repository.findByPedidoIdAndConcluidaTrueOrderById(pedidoId).stream().map(DevolucaoCompraService::resposta).toList();
    }

    /**
     * Três tempos, como o recebimento: transação curta que grava a devolução (reservando a quantidade), saga sem
     * transação e transação curta que conclui. A devolução só é apagada na falha se o estoque voltou por inteiro e o
     * abatimento nem foi tentado; senão fica pendente, e repetir retoma o mesmo id, sem baixar nem abater de novo.
     */
    public DevolucaoCompraResponse registrar(Long pedidoId, DevolucaoCompraRequest request, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Consulta consulta = transacao.execute(status -> consultar(pedidoId, request.chave()));
        if (consulta.pronta() != null) {
            return consulta.pronta();
        }
        validarDepositos(consulta.empresaId(), request); // fora da transação: não retém conexão

        Preparo preparo = transacao.execute(status -> iniciar(pedidoId, request, usuarioId));
        if (preparo.pronta() != null) {
            return preparo.pronta();
        }
        Andamento andamento = new Andamento();
        AtomicReference<DevolucaoCompraResponse> resposta = new AtomicReference<>();
        try {
            List<SagaStep<DevolucaoCompra>> passos = passos(preparo, andamento);
            passos.add(new SagaStep<DevolucaoCompra>() {
                @Override
                public String nome() {
                    return "concluir-devolucao";
                }

                @Override
                public void executar(DevolucaoCompra d) {
                    resposta.set(transacao.execute(status -> concluir(pedidoId, preparo, andamento.abatido)));
                }

                @Override
                public void compensar(DevolucaoCompra d) {
                    // último passo: não há o que compensar
                }
            });
            sagaOrchestrator.executar("DEVOLVER_COMPRA", preparo.devolucao(), passos,
                    new CompraSagaAuditor<>(sagaAuditoriaService, "DEVOLUCAO_COMPRA"));
        } catch (RuntimeException falha) {
            try {
                transacao.executeWithoutResult(status -> abandonar(pedidoId, preparo,
                        andamento.estoqueInconsistente || andamento.abatimentoTentado));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
        return resposta.get();
    }

    private Consulta consultar(Long pedidoId, String chave) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        var pronta = repository.findByPedidoIdAndChave(pedidoId, chave).filter(DevolucaoCompra::isConcluida);
        return new Consulta(pedido.getEmpresaId(), pronta.map(DevolucaoCompraService::resposta).orElse(null));
    }

    private void validarDepositos(Long empresaId, DevolucaoCompraRequest request) {
        request.itens().stream().map(DevolucaoCompraRequest.Item::depositoId).distinct().forEach(depositoId -> {
            var deposito = estoqueClient.buscarDeposito(depositoId);
            if (deposito == null || !empresaId.equals(deposito.empresaId())) {
                throw new BusinessException(ComprasErrorCode.DEVOLUCAO_DEPOSITO_INVALIDO);
            }
        });
    }

    private Preparo iniciar(Long pedidoId, DevolucaoCompraRequest request, Long usuarioId) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        var mesmaChave = repository.findByPedidoIdAndChave(pedidoId, request.chave());
        if (mesmaChave.isPresent() && mesmaChave.get().isConcluida()) {
            return new Preparo(resposta(mesmaChave.get()), null, null, null, null);
        }
        pedidoCompraService.descartarRecebimentoPendente(pedido); // recebimento ou estorno em andamento barra
        if (pedido.getSituacao() != SituacaoPedidoCompra.RECEBIDO_TOTAL
                && !importacaoRepository.existsByPedidoIdAndSituacao(pedidoId, SituacaoImportacaoNfe.CONFIRMADA)) {
            throw new ConflictException(ComprasErrorCode.DEVOLUCAO_PEDIDO_NAO_FECHADO);
        }

        // uma tentativa anterior que ficou pendente é retomada, mesmo que a tela tenha gerado outra chave
        List<String> pedidos = request.itens().stream()
                .map(i -> assinatura(i.pedidoCompraItemId(), i.quantidade(), i.depositoId(), i.loteId()))
                .sorted().toList();
        DevolucaoCompra devolucao = mesmaChave.orElseGet(() -> repository.findByPedidoIdAndConcluidaFalse(pedidoId)
                .stream()
                .filter(d -> !PedidoCompraService.emProcessamento(d.getIniciadaEm()))
                .filter(d -> d.getItens().stream().map(i -> assinatura(i.getPedidoCompraItem().getId(),
                        i.getQuantidade(), i.getDepositoId(), i.getLoteId())).sorted().toList().equals(pedidos))
                .findFirst().orElse(null));
        if (devolucao == null) {
            devolucao = repository.saveAndFlush(montar(pedido, request, usuarioId));
        } else if (PedidoCompraService.emProcessamento(devolucao.getIniciadaEm())) {
            throw new ConflictException(ComprasErrorCode.DEVOLUCAO_EM_ANDAMENTO);
        } else {
            devolucao.setChave(request.chave());
            devolucao.setMotivo(request.motivo().trim());
        }
        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        devolucao.setIniciadaEm(inicio);

        List<ItemDevolvido> itens = new ArrayList<>();
        for (DevolucaoCompraItem item : devolucao.getItens()) {
            PedidoCompraItem pedidoItem = item.getPedidoCompraItem();
            BigDecimal fator = pedidoItem.getFatorConversaoEstoque();
            String conteudo = devolucao.getId() + "|"
                    + assinatura(pedidoItem.getId(), item.getQuantidade(), item.getDepositoId(), item.getLoteId());
            String sufixo = devolucao.getId() + ":" + UUID.nameUUIDFromBytes(conteudo.getBytes(StandardCharsets.UTF_8));
            itens.add(new ItemDevolvido(item.getId(), pedidoItem.getProdutoId(), item.getDepositoId(), item.getLoteId(),
                    item.getQuantidade().multiply(fator),
                    RecebimentoCompraService.custoUnitarioEstoque(devolucao.getPedido(), pedidoItem),
                    "DEV:" + sufixo, "EDEV:" + sufixo));
        }
        return new Preparo(null, devolucao, inicio, itens, new AbaterDevolucaoClientRequest(devolucao.getId(),
                devolucao.getEmpresaId(), pedidoId, importacaoRepository.idsDoPedido(pedidoId),
                devolucao.getValorTotal()));
    }

    private static String assinatura(Long itemId, BigDecimal quantidade, Long depositoId, Long loteId) {
        return itemId + ":" + quantidade.stripTrailingZeros().toPlainString() + ":" + depositoId + ":" + loteId;
    }

    private DevolucaoCompra montar(PedidoCompra pedido, DevolucaoCompraRequest request, Long usuarioId) {
        DevolucaoCompra devolucao = DevolucaoCompra.builder()
                .empresaId(pedido.getEmpresaId())
                .pedido(pedido)
                .chave(request.chave())
                .dataDevolucao(LocalDate.now())
                .motivo(request.motivo().trim())
                .usuarioId(usuarioId)
                .valorTotal(BigDecimal.ZERO)
                .build();
        BigDecimal liquidoDoPedido = pedido.getItens().stream().map(PedidoCompraItem::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = BigDecimal.ZERO;
        for (DevolucaoCompraRequest.Item pedida : request.itens()) {
            PedidoCompraItem item = pedidoCompraService.buscarItemEntidade(pedido.getId(), pedida.pedidoCompraItemId());
            BigDecimal jaNestaDevolucao = devolucao.getItens().stream()
                    .filter(i -> i.getPedidoCompraItem().getId().equals(item.getId()))
                    .map(DevolucaoCompraItem::getQuantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal disponivel = item.getQuantidadeRecebida()
                    .subtract(repository.quantidadeDevolvida(item.getId())).subtract(jaNestaDevolucao);
            if (pedida.quantidade().compareTo(disponivel) > 0) {
                throw new BusinessException(ComprasErrorCode.DEVOLUCAO_QUANTIDADE_EXCEDE_RECEBIDO);
            }
            BigDecimal valor = valorDevolvido(pedido, item, pedida.quantidade(), liquidoDoPedido);
            total = total.add(valor);
            devolucao.getItens().add(DevolucaoCompraItem.builder()
                    .devolucao(devolucao)
                    .pedidoCompraItem(item)
                    .quantidade(pedida.quantidade())
                    .depositoId(pedida.depositoId())
                    .loteId(pedida.loteId())
                    .valor(valor)
                    .build());
        }
        devolucao.setValorTotal(total);
        return devolucao;
    }

    private DevolucaoCompraResponse concluir(Long pedidoId, Preparo preparo, BigDecimal abatido) {
        pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        DevolucaoCompra devolucao = repository.findById(preparo.devolucao().getId()).orElseThrow();
        if (!preparo.inicio().equals(devolucao.getIniciadaEm())) {
            throw new ConflictException(ComprasErrorCode.DEVOLUCAO_EM_ANDAMENTO);
        }
        devolucao.setValorAbatido(abatido);
        devolucao.setConcluida(true);
        devolucao.setIniciadaEm(null);
        if (devolucao.getValorTotal().signum() > 0) {
            eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(devolucao.getEmpresaId(), "COMPRA_DEVOLVIDA",
                    devolucao.getId(), devolucao.getValorTotal(), devolucao.getDataDevolucao(), "Pedido #" + pedidoId));
        }
        return resposta(devolucao);
    }

    private void abandonar(Long pedidoId, Preparo preparo, boolean manter) {
        pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        repository.findById(preparo.devolucao().getId())
                .filter(d -> preparo.inicio().equals(d.getIniciadaEm()))
                .ifPresent(d -> {
                    if (manter) {
                        d.setIniciadaEm(null);
                    } else {
                        repository.delete(d);
                    }
                });
    }

    /** Mesmo rateio de frete e despesas que gerou o contas a pagar. */
    private BigDecimal valorDevolvido(PedidoCompra pedido, PedidoCompraItem item, BigDecimal quantidade, BigDecimal liquido) {
        if (liquido.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return pedido.getValorTotal().multiply(item.getValorTotal()).multiply(quantidade)
                .divide(liquido.multiply(item.getQuantidade()), 2, RoundingMode.HALF_UP);
    }

    /** O passo que falha também é desfeito: sem resposta, o efeito pode ter sido feito. */
    private List<SagaStep<DevolucaoCompra>> passos(Preparo preparo, Andamento andamento) {
        List<SagaStep<DevolucaoCompra>> passos = new ArrayList<>();
        for (ItemDevolvido item : preparo.itens()) {
            passos.add(new SagaStep<DevolucaoCompra>() {
                @Override
                public String nome() {
                    return "baixar-estoque-item-" + item.id();
                }

                @Override
                public void executar(DevolucaoCompra d) {
                    try {
                        estoqueClient.registrarSaida(movimento(d, item, "SAIDA", "Devolução ao fornecedor #" + d.getId(),
                                item.chave(), item.chaveEstorno(), false));
                    } catch (RuntimeException falha) {
                        try {
                            compensar(d);
                        } catch (RuntimeException falhaAoDesfazer) {
                            falha.addSuppressed(falhaAoDesfazer);
                        }
                        throw falha;
                    }
                }

                @Override
                public void compensar(DevolucaoCompra d) {
                    try {
                        estoqueClient.registrarEntrada(movimento(d, item, "ENTRADA",
                                "Estorno da devolução #" + d.getId() + " (compensação de saga)",
                                item.chaveEstorno(), item.chave(), true));
                    } catch (RuntimeException falha) {
                        andamento.estoqueInconsistente = true;
                        throw falha;
                    }
                }
            });
        }
        passos.add(new SagaStep<DevolucaoCompra>() {
            @Override
            public String nome() {
                return "abater-contas-a-pagar";
            }

            @Override
            public void executar(DevolucaoCompra d) {
                if (preparo.abatimento().valor().signum() > 0) {
                    andamento.abatimentoTentado = true;
                    andamento.abatido = financeiroClient.abaterDevolucao(preparo.abatimento()); // idempotente por id
                }
            }

            @Override
            public void compensar(DevolucaoCompra d) {
                // o abatimento não é desfeito: a devolução fica pendente e a repetição o reaproveita
            }
        });
        return passos;
    }

    private static EstoqueMovimentoClientRequest movimento(DevolucaoCompra d, ItemDevolvido item, String tipo,
            String texto, String chave, String chaveDesfeita, boolean somenteSeAplicada) {
        return new EstoqueMovimentoClientRequest(item.produtoId(), item.depositoId(), item.loteId(), null, tipo, null,
                item.quantidadeEstoque(), item.custoUnitarioEstoque(), "DEVOLUCAO_COMPRA", d.getId(), null, texto,
                chave, chaveDesfeita, somenteSeAplicada);
    }

    private record Consulta(Long empresaId, DevolucaoCompraResponse pronta) {
    }

    private record Preparo(DevolucaoCompraResponse pronta, DevolucaoCompra devolucao, Instant inicio,
            List<ItemDevolvido> itens, AbaterDevolucaoClientRequest abatimento) {
    }

    private record ItemDevolvido(Long id, Long produtoId, Long depositoId, Long loteId, BigDecimal quantidadeEstoque,
            BigDecimal custoUnitarioEstoque, String chave, String chaveEstorno) {
    }

    private static final class Andamento {
        private boolean estoqueInconsistente;
        private boolean abatimentoTentado;
        private BigDecimal abatido = BigDecimal.ZERO;
    }

    static DevolucaoCompraResponse resposta(DevolucaoCompra d) {
        return new DevolucaoCompraResponse(d.getId(), d.getPedido().getId(), d.getDataDevolucao(), d.getMotivo(),
                d.getValorTotal(), d.getValorAbatido(), d.getValorTotal().subtract(d.getValorAbatido()),
                d.getItens().stream().map(i -> new DevolucaoCompraResponse.Item(i.getPedidoCompraItem().getId(),
                        i.getPedidoCompraItem().getProdutoId(), i.getQuantidade(), i.getValor())).toList(),
                d.getEstornadaEm(), d.getMotivoEstorno());
    }
}
