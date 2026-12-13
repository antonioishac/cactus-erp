package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;

public record VendaPdvPagamentoResponse(
        Long id,
        Long formaPagamentoId,
        String codigoPagamentoNfce,
        String descricao,
        BigDecimal valor,
        String nsu,
        String rede,
        String cartaoDebitoCredito,
        String autorizacao,
        String bandeira,
        Integer parcelas,
        String tefTransacaoId,
        boolean estornado) {
}
