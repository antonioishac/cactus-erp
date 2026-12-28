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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional(readOnly = true)
    public List<DevolucaoCompraResponse> listar(Long pedidoId) {
        pedidoCompraService.buscarEntidade(pedidoId);
        return repository.findByPedidoIdOrderById(pedidoId).stream().map(this::resposta).toList();
    }

    @Transactional
    public DevolucaoCompraResponse registrar(Long pedidoId, DevolucaoCompraRequest request, Long usuarioId) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        var anterior = repository.findByPedidoIdAndChave(pedidoId, request.chave());
        if (anterior.isPresent()) {
            return resposta(anterior.get());
        }
        if (pedido.getSituacao() != SituacaoPedidoCompra.RECEBIDO_TOTAL
                && !importacaoRepository.existsByPedidoIdAndSituacao(pedidoId, SituacaoImportacaoNfe.CONFIRMADA)) {
            throw new ConflictException(ComprasErrorCode.DEVOLUCAO_PEDIDO_NAO_FECHADO);
        }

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
            PedidoCompraItem item = pedidoCompraService.buscarItemEntidade(pedidoId, pedida.pedidoCompraItemId());
            BigDecimal jaNestaDevolucao = devolucao.getItens().stream()
                    .filter(i -> i.getPedidoCompraItem().getId().equals(item.getId()))
                    .map(DevolucaoCompraItem::getQuantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal disponivel = item.getQuantidadeRecebida()
                    .subtract(repository.quantidadeDevolvida(item.getId())).subtract(jaNestaDevolucao);
            if (pedida.quantidade().compareTo(disponivel) > 0) {
                throw new BusinessException(ComprasErrorCode.DEVOLUCAO_QUANTIDADE_EXCEDE_RECEBIDO);
            }
            var deposito = estoqueClient.buscarDeposito(pedida.depositoId());
            if (deposito == null || !pedido.getEmpresaId().equals(deposito.empresaId())) {
                throw new BusinessException(ComprasErrorCode.DEVOLUCAO_DEPOSITO_INVALIDO);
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
        devolucao = repository.saveAndFlush(devolucao);

        sagaOrchestrator.executar("DEVOLVER_COMPRA", devolucao, passos(devolucao),
                new CompraSagaAuditor<>(sagaAuditoriaService, "DEVOLUCAO_COMPRA"));
        return resposta(devolucao);
    }

    /** Mesmo rateio de frete e despesas que gerou o contas a pagar. */
    private BigDecimal valorDevolvido(PedidoCompra pedido, PedidoCompraItem item, BigDecimal quantidade, BigDecimal liquido) {
        if (liquido.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return pedido.getValorTotal().multiply(item.getValorTotal()).multiply(quantidade)
                .divide(liquido.multiply(item.getQuantidade()), 2, RoundingMode.HALF_UP);
    }

    private List<SagaStep<DevolucaoCompra>> passos(DevolucaoCompra devolucao) {
        List<SagaStep<DevolucaoCompra>> passos = new ArrayList<>();
        for (DevolucaoCompraItem item : devolucao.getItens()) {
            passos.add(new SagaStep<DevolucaoCompra>() {
                @Override
                public String nome() {
                    return "baixar-estoque-item-" + item.getId();
                }

                @Override
                public void executar(DevolucaoCompra d) {
                    estoqueClient.registrarSaida(movimento(d, item, "SAIDA", "Devolução ao fornecedor #" + d.getId()));
                }

                @Override
                public void compensar(DevolucaoCompra d) {
                    estoqueClient.registrarEntrada(movimento(d, item, "ENTRADA",
                            "Estorno da devolução #" + d.getId() + " (compensação de saga)"));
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
                if (d.getValorTotal().signum() > 0) {
                    d.setValorAbatido(financeiroClient.abaterDevolucao(new AbaterDevolucaoClientRequest(
                            d.getId(), d.getEmpresaId(), d.getPedido().getId(),
                            importacaoRepository.idsDoPedido(d.getPedido().getId()), d.getValorTotal())));
                }
            }

            @Override
            public void compensar(DevolucaoCompra d) {
                // último passo: não há o que compensar
            }
        });
        return passos;
    }

    private EstoqueMovimentoClientRequest movimento(DevolucaoCompra d, DevolucaoCompraItem item, String tipo, String texto) {
        BigDecimal fator = item.getPedidoCompraItem().getFatorConversaoEstoque();
        return new EstoqueMovimentoClientRequest(item.getPedidoCompraItem().getProdutoId(), item.getDepositoId(),
                item.getLoteId(), null, tipo, null, item.getQuantidade().multiply(fator),
                item.getPedidoCompraItem().getValorUnitario().divide(fator, 6, RoundingMode.HALF_UP),
                "DEVOLUCAO_COMPRA", d.getId(), null, texto);
    }

    private DevolucaoCompraResponse resposta(DevolucaoCompra d) {
        return new DevolucaoCompraResponse(d.getId(), d.getPedido().getId(), d.getDataDevolucao(), d.getMotivo(),
                d.getValorTotal(), d.getValorAbatido(), d.getValorTotal().subtract(d.getValorAbatido()),
                d.getItens().stream().map(i -> new DevolucaoCompraResponse.Item(i.getPedidoCompraItem().getId(),
                        i.getPedidoCompraItem().getProdutoId(), i.getQuantidade(), i.getValor())).toList());
    }
}
