package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import java.math.BigDecimal;

/**
 * Porta para um provedor de pagamento (Mercado Pago, Asaas, ...). Cada implementação é um bean com {@link #nome()}
 * único; existem o {@link SimuladorGatewayPagamento} e o {@link MercadoPagoGatewayPagamento}. O webhook é autenticado por assinatura do provedor.
 */
public interface GatewayPagamento {

    /** Identificador gravado em {@code pagamento_pedido.gateway} e usado na rota do webhook. */
    String nome();

    Cobranca criarCobranca(Long pedidoId, FormaPagamentoLoja forma, BigDecimal valor);

    /**
     * Cobrança completa do Checkout v2 (PIX com expiração, cartão tokenizado e parcelado, boleto). O padrão delega a
     * {@link #criarCobranca} e devolve pendente — adaptadores antigos (Mercado Pago) continuam funcionando.
     */
    default ResultadoCobranca cobrar(SolicitacaoCobranca solicitacao) {
        Cobranca c = criarCobranca(solicitacao.pedidoId(), solicitacao.forma(), solicitacao.valor());
        return ResultadoCobranca.pendente(c.referenciaExterna(), c.codigoPagamento());
    }

    /** Devolve o valor ao comprador; lança exceção se o gateway recusar ou estiver indisponível. */
    void reembolsar(String referenciaExterna, BigDecimal valor);

    /** Igual, com chave de idempotência do chamador (distingue dois reembolsos parciais de mesmo valor). */
    default void reembolsar(String referenciaExterna, BigDecimal valor, String chaveIdempotencia) {
        reembolsar(referenciaExterna, valor);
    }

    /** Confere a autenticidade do webhook (cada provedor assina de um jeito: corpo, cabeçalhos, query). */
    boolean assinaturaValida(WebhookRequest requisicao);

    /** Traduz o corpo do webhook; {@code null} quando o evento não interessa (ex.: tipo desconhecido). */
    EventoPagamento interpretar(WebhookRequest requisicao);

    record Cobranca(String referenciaExterna, String codigoPagamento) {
    }

    record EventoPagamento(String referenciaExterna, Resultado resultado) {
    }

    enum Resultado {
        APROVADO,
        RECUSADO
    }
}
