package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Devolve ao comprador o dinheiro de pagamentos aprovados de um pedido que não vai ser entregue (cancelamento depois
 * de pago, ou aprovação que chega depois do cancelamento). Se o gateway falhar, a exceção desfaz a transação de quem
 * chamou — o pedido NÃO fica cancelado sem reembolso; basta repetir a operação.
 */
@Slf4j
@Service
public class ReembolsoPagamentoService {

    private final PagamentoPedidoRepository repository;
    private final Map<String, GatewayPagamento> gateways;

    public ReembolsoPagamentoService(PagamentoPedidoRepository repository, List<GatewayPagamento> gateways) {
        this.repository = repository;
        this.gateways = gateways.stream().collect(Collectors.toMap(GatewayPagamento::nome, Function.identity()));
    }

    /** Reembolsa todo pagamento APROVADO do pedido. Idempotente: pagamentos já reembolsados são ignorados. */
    @Transactional
    public java.math.BigDecimal reembolsarPedido(Long pedidoId) {
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        for (PagamentoPedido pagamento : repository.findByPedidoIdAndSituacao(pedidoId, SituacaoPagamento.APROVADO)) {
            reembolsar(pagamento);
            total = total.add(pagamento.getValor());
        }
        return total;
    }

    /**
     * Vale-troca no lugar do estorno: nada vai ao gateway. No pedido inteiro os pagamentos aprovados são dados como
     * devolvidos (o valor virou crédito) e não podem ser estornados de novo; na devolução parcial o pagamento segue como
     * está, como no estorno parcial. Devolve o valor convertido em crédito.
     */
    @Transactional
    public java.math.BigDecimal converterEmCredito(Long pedidoId, java.math.BigDecimal valorParcial) {
        java.math.BigDecimal pago = java.math.BigDecimal.ZERO;
        java.util.List<PagamentoPedido> aprovados = repository.findByPedidoIdAndSituacao(pedidoId, SituacaoPagamento.APROVADO);
        for (PagamentoPedido pagamento : aprovados) {
            pago = pago.add(pagamento.getValor());
        }
        if (valorParcial == null) {
            aprovados.forEach(p -> p.setSituacao(SituacaoPagamento.REEMBOLSADO));
            return pago;
        }
        return valorParcial.min(pago);
    }

    /** Reembolsa um pagamento específico (já travado por quem chama, quando preciso). */
    /** Reembolso de parte do pedido. Devolve quanto saiu pelo gateway (menos que o pedido se não houve pagamento). */
    @Transactional
    public java.math.BigDecimal reembolsarValor(Long pedidoId, java.math.BigDecimal valor) {
        java.math.BigDecimal restante = valor;
        for (PagamentoPedido pagamento : repository.findByPedidoIdAndSituacao(pedidoId, SituacaoPagamento.APROVADO)) {
            java.math.BigDecimal parte = restante.min(pagamento.getValor());
            if (parte.signum() <= 0) {
                break;
            }
            if (parte.compareTo(pagamento.getValor()) == 0) {
                reembolsar(pagamento);
            } else {
                noGateway(pagamento, parte);
            }
            restante = restante.subtract(parte);
        }
        return valor.subtract(restante);
    }

    @Transactional
    public void reembolsar(PagamentoPedido pagamento) {
        if (pagamento.getSituacao() != SituacaoPagamento.APROVADO) {
            return;
        }
        noGateway(pagamento, pagamento.getValor());
        pagamento.setSituacao(SituacaoPagamento.REEMBOLSADO);
    }

    private void noGateway(PagamentoPedido pagamento, java.math.BigDecimal valor) {
        GatewayPagamento gateway = gateways.get(pagamento.getGateway());
        if (gateway == null) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_FALHOU);
        }
        try {
            gateway.reembolsar(pagamento.getReferenciaExterna(), valor);
        } catch (RuntimeException e) {
            log.error("Reembolso do pagamento {} falhou no gateway {}", pagamento.getId(), pagamento.getGateway(), e);
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_FALHOU);
        }
    }
}
