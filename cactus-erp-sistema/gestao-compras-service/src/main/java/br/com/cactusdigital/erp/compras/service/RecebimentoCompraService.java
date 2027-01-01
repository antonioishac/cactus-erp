package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.dto.RecebimentoCompraItemRequest;
import br.com.cactusdigital.erp.compras.dto.RecebimentoCompraRequest;
import br.com.cactusdigital.erp.compras.dto.RecebimentoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.RecebimentoCompra;
import br.com.cactusdigital.erp.compras.entity.RecebimentoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.compras.event.PrecoCompraAtualizadoEvent;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.mapper.ComprasMapper;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraItemRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Confirma o recebimento (total ou parcial) de um {@link PedidoCompra}. Cross-serviço
 * orquestrado via {@link SagaOrchestrator} (piloto original em
 * {@code vendas-service.VendaService#confirmar}, ver Javadoc lá): N passos "dar-entrada-
 * estoque-item-X" (uma {@link EstoqueClient#registrarEntrada} por item, na unidade de
 * <b>estoque</b> — quantidade × fatorConversao, custo unitário ÷ fatorConversao, nunca na
 * unidade de compra do pedido) seguidos, quando este recebimento completa o pedido pela
 * primeira vez, de 1 passo "gerar-contas-a-pagar". Se um passo falhar, os já executados
 * são compensados em ordem reversa antes da exceção original ser relançada — ver Javadoc
 * de {@link SagaOrchestrator} pro que isso garante (e pro que continua sendo limitação
 * aceita). Toda execução é auditada em {@code SagaExecucao}/{@code SagaExecucaoPasso}
 * (via {@code CompraSagaAuditor}), consultável em {@code GET /api/v1/sagas}.
 */
@Service
@RequiredArgsConstructor
public class RecebimentoCompraService {

    private final RecebimentoCompraRepository repository;
    private final RecebimentoCompraItemRepository itemRepository;
    private final PedidoCompraService pedidoCompraService;
    private final ImportacaoNfeRepository importacaoRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final SagaOrchestrator sagaOrchestrator;
    private final SagaAuditoriaService sagaAuditoriaService;
    private final ComprasMapper mapper;
    private final ApplicationEventPublisher eventPublisher;
    private final CadastroClient cadastroClient;
    private final PlatformTransactionManager transactionManager;

    @Transactional(readOnly = true)
    public Page<RecebimentoCompraResponse> listarPorPedido(Long pedidoId, Pageable pageable) {
        Long emAndamento = pedidoCompraService.buscarEntidade(pedidoId).getRecebimentoPendenteId();
        Page<RecebimentoCompra> pagina = emAndamento == null ? repository.findByPedidoId(pedidoId, pageable)
                : repository.findByPedidoIdAndIdNot(pedidoId, emAndamento, pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, RecebimentoCompra::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public RecebimentoCompraResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /**
     * Três tempos, para não segurar conexão do banco durante chamadas remotas: transação curta que valida, grava o
     * recebimento e marca o pedido; saga (cadastro, estoque, financeiro) sem transação; transação curta que aplica as
     * quantidades ao pedido. As chaves de idempotência dependem do conteúdo, então repetir o mesmo recebimento depois
     * de uma falha não lança duas vezes.
     */
    public RecebimentoCompraResponse registrar(RecebimentoCompraRequest request, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Preparo preparo = transacao.execute(status -> iniciar(request, usuarioId));
        AtomicReference<RecebimentoCompraResponse> resposta = new AtomicReference<>();
        try {
            // produto excluído depois do pedido: recusa antes de movimentar qualquer coisa
            preparo.itens().stream().map(ItemParaEstoque::produtoId).distinct().forEach(cadastroClient::buscarProduto);

            List<SagaStep<RecebimentoCompra>> passos = construirPassos(preparo);
            // Último passo: se a gravação local falhar, a saga compensa estoque e títulos.
            passos.add(new SagaStep<RecebimentoCompra>() {
                @Override
                public String nome() {
                    return "concluir-recebimento";
                }

                @Override
                public void executar(RecebimentoCompra r) {
                    resposta.set(transacao.execute(status -> concluir(request, preparo)));
                }
            });
            sagaOrchestrator.executar("RECEBER_COMPRA", preparo.recebimento(), passos,
                    new CompraSagaAuditor<>(sagaAuditoriaService, "RECEBIMENTO_COMPRA"));
        } catch (RuntimeException falha) {
            try {
                transacao.executeWithoutResult(status -> abandonar(request.pedidoId(), preparo.inicio()));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
        return resposta.get();
    }

    private Preparo iniciar(RecebimentoCompraRequest request, Long usuarioId) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(request.pedidoId());
        boolean situacaoValida = pedido.getSituacao() == SituacaoPedidoCompra.ENVIADO
                || pedido.getSituacao() == SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO;
        if (!situacaoValida) {
            throw new ConflictException(ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        pedidoCompraService.descartarRecebimentoPendente(pedido);

        // contas a pagar de pedido recebido por XML vêm das duplicatas da nota: digitar o resto cobraria em dobro
        if (importacaoRepository.existsByPedidoIdAndSituacao(pedido.getId(), SituacaoImportacaoNfe.CONFIRMADA)) {
            throw new ConflictException(ComprasErrorCode.PEDIDO_RECEBIDO_POR_NFE);
        }
        if (request.chaveAcessoNfe() != null && importacaoRepository
                .existsByChaveAcessoAndSituacao(request.chaveAcessoNfe(), SituacaoImportacaoNfe.CONFIRMADA)) {
            throw new ConflictException(ComprasErrorCode.NFE_JA_IMPORTADA);
        }

        RecebimentoCompra recebimento = repository.save(RecebimentoCompra.builder()
                .pedido(pedido)
                .usuarioId(usuarioId)
                .dataRecebimento(request.dataRecebimento())
                .numeroNotaFiscal(request.numeroNotaFiscal())
                .chaveAcessoNfe(request.chaveAcessoNfe())
                .observacao(request.observacao())
                .build());

        Map<Long, BigDecimal> nestaChamada = new HashMap<>();
        List<ItemParaEstoque> itens = new ArrayList<>();
        for (int i = 0; i < request.itens().size(); i++) {
            itens.add(prepararItem(recebimento, request.itens().get(i), i, nestaChamada));
        }
        boolean completaPedido = pedido.getItens().stream().allMatch(item -> item.getQuantidadeRecebida()
                .add(nestaChamada.getOrDefault(item.getId(), BigDecimal.ZERO)).compareTo(item.getQuantidade()) >= 0);

        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        pedido.setRecebimentoIniciadoEm(inicio);
        pedido.setRecebimentoPendenteId(recebimento.getId());
        return new Preparo(recebimento, pedido, inicio, itens, completaPedido);
    }

    private ItemParaEstoque prepararItem(RecebimentoCompra recebimento, RecebimentoCompraItemRequest itemRequest,
            int indice, Map<Long, BigDecimal> nestaChamada) {
        PedidoCompraItem pedidoItem = pedidoCompraService.buscarItemEntidade(
                recebimento.getPedido().getId(), itemRequest.pedidoCompraItemId());

        BigDecimal anterior = nestaChamada.getOrDefault(pedidoItem.getId(), BigDecimal.ZERO);
        if (itemRequest.quantidadeRecebida().compareTo(pedidoItem.getQuantidadePendente().subtract(anterior)) > 0) {
            throw new BusinessException(ComprasErrorCode.RECEBIMENTO_QUANTIDADE_EXCEDE_PEDIDO);
        }
        nestaChamada.put(pedidoItem.getId(), anterior.add(itemRequest.quantidadeRecebida()));

        // custo/quantidade convertidos da unidade de COMPRA (a do pedido) pra unidade de
        // ESTOQUE (a que o controle-estoque-service entende) — ver Javadoc da classe.
        BigDecimal quantidadeEstoque = itemRequest.quantidadeRecebida().multiply(pedidoItem.getFatorConversaoEstoque());
        BigDecimal custoUnitarioEstoque = custoUnitarioEstoque(recebimento.getPedido(), pedidoItem);

        // save explícito: GenerationType.IDENTITY só atribui o id no INSERT de verdade.
        RecebimentoCompraItem item = itemRepository.save(RecebimentoCompraItem.builder()
                .recebimento(recebimento)
                .pedidoCompraItem(pedidoItem)
                .quantidadeRecebida(itemRequest.quantidadeRecebida())
                .depositoId(itemRequest.depositoId())
                .loteId(itemRequest.loteId())
                .build());
        recebimento.getItens().add(item);

        String conteudo = String.join("|", numero(pedidoItem.getQuantidadeRecebida()), numero(quantidadeEstoque),
                String.valueOf(itemRequest.depositoId()), String.valueOf(itemRequest.loteId()));
        String chave = pedidoItem.getId() + ":" + indice + ":"
                + UUID.nameUUIDFromBytes(conteudo.getBytes(StandardCharsets.UTF_8));
        return new ItemParaEstoque(item.getId(), pedidoItem.getProdutoId(), itemRequest.depositoId(),
                itemRequest.loteId(), quantidadeEstoque, custoUnitarioEstoque, "REC:" + chave, "EREC:" + chave);
    }

    /**
     * Custo por unidade de estoque: o que se paga de fato pelo item — líquido de desconto, com o rateio proporcional
     * de frete, seguro e outras despesas (o mesmo rateio do contas a pagar e da devolução).
     */
    static BigDecimal custoUnitarioEstoque(PedidoCompra pedido, PedidoCompraItem item) {
        BigDecimal liquido = pedido.getItens().stream().map(PedidoCompraItem::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (liquido.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return pedido.getValorTotal().multiply(item.getValorTotal())
                .divide(liquido.multiply(item.getQuantidade()).multiply(item.getFatorConversaoEstoque()),
                        6, RoundingMode.HALF_UP);
    }

    private static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }

    private RecebimentoCompraResponse concluir(RecebimentoCompraRequest request, Preparo preparo) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(request.pedidoId());
        if (!preparo.inicio().equals(pedido.getRecebimentoIniciadoEm())) {
            throw new ConflictException(ComprasErrorCode.RECEBIMENTO_EM_ANDAMENTO);
        }
        RecebimentoCompra recebimento = buscarEntidade(preparo.recebimento().getId());
        recebimento.getItens().forEach(item -> item.getPedidoCompraItem().setQuantidadeRecebida(
                item.getPedidoCompraItem().getQuantidadeRecebida().add(item.getQuantidadeRecebida())));
        pedidoCompraService.verificarTransicaoParaRecebidoTotal(pedido.getId());
        pedido.setRecebimentoIniciadoEm(null);
        pedido.setRecebimentoPendenteId(null);
        publicarPrecos(pedido, recebimento);

        if (preparo.completaPedido()) {
            // Contabilização automática: entregue só após o commit, nunca derruba o recebimento.
            eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(pedido.getEmpresaId(), "COMPRA_RECEBIDA",
                    pedido.getId(), pedido.getValorTotal(), request.dataRecebimento(), "Pedido #" + pedido.getId()));
        }
        return mapper.toResponse(recebimento);
    }

    /** Último preço de compra (líquido) e custo por unidade de estoque, como na entrada por XML. */
    private void publicarPrecos(PedidoCompra pedido, RecebimentoCompra recebimento) {
        recebimento.getItens().stream().map(RecebimentoCompraItem::getPedidoCompraItem)
                .collect(Collectors.toMap(PedidoCompraItem::getProdutoId, i -> i, (a, b) -> b)).values()
                .forEach(i -> eventPublisher.publishEvent(new PrecoCompraAtualizadoEvent(i.getProdutoId(),
                        i.getValorTotal().divide(i.getQuantidade().multiply(i.getFatorConversaoEstoque()), 6,
                                RoundingMode.HALF_UP),
                        custoUnitarioEstoque(pedido, i))));
    }

    private void abandonar(Long pedidoId, Instant inicio) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        if (inicio.equals(pedido.getRecebimentoIniciadoEm())) {
            pedido.setRecebimentoIniciadoEm(null);
            pedidoCompraService.descartarRecebimentoPendente(pedido);
        }
    }

    /**
     * Um passo "dar-entrada-estoque-item-X" por item (compensado por uma {@code SAIDA} {@code ESTORNO_COMPRA}) e,
     * quando o recebimento completa o pedido, "gerar-contas-a-pagar". O passo que falha também é desfeito aqui: sem
     * resposta, o efeito pode ter sido feito, e a saga só compensa os anteriores.
     */
    private List<SagaStep<RecebimentoCompra>> construirPassos(Preparo preparo) {
        PedidoCompra pedido = preparo.pedido();
        List<SagaStep<RecebimentoCompra>> passos = new ArrayList<>();
        for (ItemParaEstoque item : preparo.itens()) {
            passos.add(new SagaStep<RecebimentoCompra>() {
                @Override
                public String nome() {
                    return "dar-entrada-estoque-item-" + item.recebimentoCompraItemId();
                }

                @Override
                public void executar(RecebimentoCompra r) {
                    try {
                        estoqueClient.registrarEntrada(new EstoqueMovimentoClientRequest(
                                item.produtoId(), item.depositoId(), item.loteId(), null,
                                "ENTRADA", null, item.quantidadeEstoque(), item.custoUnitarioEstoque(),
                                "COMPRA", r.getId(), null,
                                "Recebimento #" + r.getId() + " — pedido #" + pedido.getId(),
                                item.chave(), item.chaveEstorno(), false));
                    } catch (RuntimeException falha) {
                        tentarDesfazer(() -> compensar(r), falha);
                        throw falha;
                    }
                }

                @Override
                public void compensar(RecebimentoCompra r) {
                    estoqueClient.registrarSaida(new EstoqueMovimentoClientRequest(
                            item.produtoId(), item.depositoId(), item.loteId(), null,
                            "SAIDA", null, item.quantidadeEstoque(), item.custoUnitarioEstoque(),
                            "ESTORNO_COMPRA", r.getId(), null,
                            "Estorno do recebimento #" + r.getId() + " (compensação de saga)",
                            item.chaveEstorno(), item.chave(), true));
                }
            });
        }
        if (preparo.completaPedido()) {
            passos.add(new SagaStep<RecebimentoCompra>() {
                @Override
                public String nome() {
                    return "gerar-contas-a-pagar";
                }

                @Override
                public void executar(RecebimentoCompra r) {
                    try {
                        pedidoCompraService.gerarContasPagar(pedido);
                    } catch (RuntimeException falha) {
                        tentarDesfazer(() -> compensar(r), falha);
                        throw falha;
                    }
                }

                @Override
                public void compensar(RecebimentoCompra r) {
                    financeiroClient.estornarContasDeCompra(pedido.getId());
                }
            });
        }
        return passos;
    }

    private static void tentarDesfazer(Runnable desfazer, RuntimeException falhaOriginal) {
        try {
            desfazer.run();
        } catch (RuntimeException falha) {
            falhaOriginal.addSuppressed(falha);
        }
    }

    private record Preparo(RecebimentoCompra recebimento, PedidoCompra pedido, Instant inicio,
            List<ItemParaEstoque> itens, boolean completaPedido) {
    }

    /** Valores já convertidos pra unidade de estoque e as chaves de idempotência do movimento. */
    private record ItemParaEstoque(
            Long recebimentoCompraItemId,
            Long produtoId,
            Long depositoId,
            Long loteId,
            BigDecimal quantidadeEstoque,
            BigDecimal custoUnitarioEstoque,
            String chave,
            String chaveEstorno) {
    }

    private RecebimentoCompra buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Recebimento de compra", id));
    }
}
