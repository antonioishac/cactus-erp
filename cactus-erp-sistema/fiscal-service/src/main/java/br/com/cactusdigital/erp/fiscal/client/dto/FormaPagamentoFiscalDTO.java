package br.com.cactusdigital.erp.fiscal.client.dto;

/**
 * Subconjunto do {@code FormaPagamentoResponse} (cadastro-base-service) usado na NF-e. {@code codigoPagamentoNfce} é o
 * {@code tPag} da SEFAZ (tabela de meios de pagamento, 2 dígitos) cadastrado na própria forma de pagamento.
 */
public record FormaPagamentoFiscalDTO(Long id, String descricao, String codigoPagamentoNfce) {
}
