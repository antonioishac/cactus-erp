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

    @org.springframework.beans.factory.annotation.Autowired
    private PushService pushService;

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
            java.math.BigDecimal parte = restante.min(pagamento.saldoReembolsavel());
            if (parte.signum() <= 0) {
                continue;
            }
            if (parte.compareTo(pagamento.saldoReembolsavel()) == 0) {
                reembolsar(pagamento);
            } else {
                noGateway(pagamento, parte);
                pagamento.setValorReembolsado(pagamento.getValorReembolsado().add(parte));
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
        java.math.BigDecimal saldo = pagamento.saldoReembolsavel();
        if (saldo.signum() > 0) {
            noGateway(pagamento, saldo);
        }
        pagamento.setValorReembolsado(pagamento.getValor());
        pagamento.setSituacao(SituacaoPagamento.REEMBOLSADO);
        pushService.pagamento(pagamento);
    }

    /**
     * Reembolso pedido pelo lojista sobre um pagamento (total ou parcial). Trava o pagamento; o parcial fica APROVADO com
     * {@code valorReembolsado} somado, o total (ou o que zera o saldo) vira REEMBOLSADO. Não cancela o pedido.
     */
    @Transactional
    public PagamentoPedido reembolsarPagamento(Long pagamentoId, java.math.BigDecimal valor) {
        PagamentoPedido pagamento = repository.buscarParaAtualizarPorId(pagamentoId)
                .orElseThrow(() -> br.com.cactusdigital.erp.common.exception.NotFoundException.of("Pagamento", pagamentoId));
        if (pagamento.getSituacao() != SituacaoPagamento.APROVADO) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ESTADO_INVALIDO);
        }
        java.math.BigDecimal saldo = pagamento.saldoReembolsavel();
        if (valor != null && (valor.signum() <= 0 || valor.compareTo(saldo) > 0)) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_VALOR_REEMBOLSO_INVALIDO);
        }
        if (valor == null || valor.compareTo(saldo) == 0) {
            reembolsar(pagamento);
        } else {
            noGateway(pagamento, valor);
            pagamento.setValorReembolsado(pagamento.getValorReembolsado().add(valor));
        }
        return pagamento;
    }

    /** Cancela no gateway a autorização de um pagamento que não será capturado (recusado na análise). */
    public void estornarAutorizacao(PagamentoPedido pagamento) {
        noGateway(pagamento, pagamento.getValor());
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
