package br.com.cactusdigital.erp.loja.gateway;

/**
 * Resposta do gateway à cobrança. PIX e boleto nascem {@code PENDENTE} (confirmação por webhook); cartão já volta
 * {@code APROVADO} ou {@code RECUSADO}.
 */
public record ResultadoCobranca(
        String referenciaExterna,
        String codigoPagamento,
        Situacao situacao,
        String motivoRecusa) {

    public enum Situacao {
        PENDENTE,
        APROVADO,
        RECUSADO
    }

    public static ResultadoCobranca pendente(String referencia, String codigo) {
        return new ResultadoCobranca(referencia, codigo, Situacao.PENDENTE, null);
    }
}
