package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import java.math.BigDecimal;

/**
 * Porta para um provedor de pagamento (Mercado Pago, Asaas, ...). Cada implementação é um bean com {@link #nome()}
 * único; hoje só existe o {@link SimuladorGatewayPagamento}. O webhook é autenticado por assinatura do provedor.
 */
public interface GatewayPagamento {

    /** Identificador gravado em {@code pagamento_pedido.gateway} e usado na rota do webhook. */
    String nome();

    Cobranca criarCobranca(Long pedidoId, FormaPagamentoLoja forma, BigDecimal valor);

    /** Devolve o valor ao comprador; lança exceção se o gateway recusar ou estiver indisponível. */
    void reembolsar(String referenciaExterna, BigDecimal valor);

    /** Confere a assinatura do webhook sobre o corpo bruto recebido. */
    boolean assinaturaValida(String corpo, String assinatura);

    /** Traduz o corpo do webhook; {@code null} quando o evento não interessa (ex.: tipo desconhecido). */
    EventoPagamento interpretar(String corpo);

    record Cobranca(String referenciaExterna, String codigoPagamento) {
    }

    record EventoPagamento(String referenciaExterna, Resultado resultado) {
    }

    enum Resultado {
        APROVADO,
        RECUSADO
    }
}
