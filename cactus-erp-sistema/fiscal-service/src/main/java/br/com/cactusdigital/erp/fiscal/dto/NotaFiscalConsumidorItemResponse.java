package br.com.cactusdigital.erp.fiscal.dto;

import java.math.BigDecimal;

public record NotaFiscalConsumidorItemResponse(
        Long id,
        Integer numeroItem,
        Long varianteProdutoLojaId,
        String descricao,
        String ncm,
        String csosn,
        String cstIcms,
        String cstPis,
        String cstCofins,
        String cstIbsCbs,
        String classificacaoIbsCbs,
        BigDecimal valorIbs,
        BigDecimal valorCbs,
        BigDecimal quantidade,
        BigDecimal valorUnitario,
        BigDecimal valorTotal) {
}
