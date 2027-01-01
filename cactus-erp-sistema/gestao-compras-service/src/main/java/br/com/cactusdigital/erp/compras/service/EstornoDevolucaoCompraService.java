package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.dto.DevolucaoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.DevolucaoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.compras.repository.DevolucaoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Desfaz uma devolução lançada errado: a mercadoria volta ao estoque, o abatimento do contas a pagar é estornado e o
 * lançamento contábil é revertido. Cada passo é idempotente (chave no estoque, baixa já estornada no financeiro), então
 * uma falha no meio se resolve repetindo a ação.
 */
@Service
@RequiredArgsConstructor
public class EstornoDevolucaoCompraService {

    private final DevolucaoCompraRepository repository;
    private final PedidoCompraService pedidoCompraService;
    private final ImportacaoNfeRepository importacaoRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;

    private record Preparo(DevolucaoCompraResponse pronta, Instant marca, List<EstoqueMovimentoClientRequest> entradas,
            List<Long> importacoes, boolean abateu) {
    }

    public DevolucaoCompraResponse estornar(Long pedidoId, Long devolucaoId, String motivo, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Preparo preparo = transacao.execute(status -> preparar(pedidoId, devolucaoId));
        if (preparo.pronta() != null) {
            return preparo.pronta();
        }
        try {
            // o financeiro é o passo que pode recusar: vem antes para a recusa não mexer no estoque
            if (preparo.abateu()) {
                financeiroClient.estornarAbatimentoDevolucao(pedidoId, preparo.importacoes(), devolucaoId, motivo.trim());
            }
            preparo.entradas().forEach(estoqueClient::registrarEntrada);
            return transacao.execute(status -> concluir(pedidoId, devolucaoId, preparo.marca(), motivo.trim(), usuarioId));
        } catch (RuntimeException falha) {
            try {
                transacao.executeWithoutResult(status -> pedidoCompraService.liberarMarca(pedidoId, preparo.marca()));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
    }

    private Preparo preparar(Long pedidoId, Long devolucaoId) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        DevolucaoCompra devolucao = buscar(pedidoId, devolucaoId);
        if (devolucao.getEstornadaEm() != null) {
            return new Preparo(DevolucaoCompraService.resposta(devolucao), null, null, null, false);
        }
        List<EstoqueMovimentoClientRequest> entradas = devolucao.getItens().stream().map(item -> {
            var pedidoItem = item.getPedidoCompraItem();
            return new EstoqueMovimentoClientRequest(pedidoItem.getProdutoId(), item.getDepositoId(), item.getLoteId(), null,
                    "ENTRADA", null, item.getQuantidade().multiply(pedidoItem.getFatorConversaoEstoque()),
                    RecebimentoCompraService.custoUnitarioEstoque(pedido, pedidoItem), "DEVOLUCAO_COMPRA",
                    devolucaoId, null, "Estorno da devolução #" + devolucaoId, "EDEVM:" + devolucaoId + ":" + item.getId(),
                    null, false);
        }).toList();
        return new Preparo(null, pedidoCompraService.marcarEmProcessamento(pedido), entradas,
                importacaoRepository.idsDoPedido(pedidoId), devolucao.getValorAbatido().signum() > 0);
    }

    private DevolucaoCompraResponse concluir(Long pedidoId, Long devolucaoId, Instant marca, String motivo, Long usuarioId) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(pedidoId);
        pedidoCompraService.exigirMarca(pedido, marca);
        pedido.setRecebimentoIniciadoEm(null);
        DevolucaoCompra devolucao = buscar(pedidoId, devolucaoId);
        devolucao.setEstornadaEm(Instant.now());
        devolucao.setMotivoEstorno(motivo);
        devolucao.setEstornoUsuarioId(usuarioId);
        eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(devolucao.getEmpresaId(), "COMPRA_DEVOLVIDA",
                devolucaoId, motivo));
        return DevolucaoCompraService.resposta(devolucao);
    }

    private DevolucaoCompra buscar(Long pedidoId, Long devolucaoId) {
        return repository.findById(devolucaoId)
                .filter(d -> d.isConcluida() && d.getPedido().getId().equals(pedidoId))
                .orElseThrow(() -> NotFoundException.of("Devolução de compra", devolucaoId));
    }
}
