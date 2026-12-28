package br.com.cactusdigital.erp.fiscal.dto;

import java.math.BigDecimal;

/** Totais das notas autorizadas do período por modelo, CFOP e CST/CSOSN. */
public record ResumoCfopItem(String modelo, String cfop, String cst, BigDecimal produtos, BigDecimal desconto,
                             BigDecimal baseIcms, BigDecimal icms, BigDecimal st, BigDecimal ipi, BigDecimal ibs,
                             BigDecimal cbs) {

    /** NFC-e: o item não guarda CFOP, desconto, ST nem IPI. */
    public ResumoCfopItem(String modelo, String cst, BigDecimal produtos, BigDecimal baseIcms, BigDecimal icms,
                          BigDecimal ibs, BigDecimal cbs) {
        this(modelo, null, cst, produtos, null, baseIcms, icms, null, null, ibs, cbs);
    }
}
