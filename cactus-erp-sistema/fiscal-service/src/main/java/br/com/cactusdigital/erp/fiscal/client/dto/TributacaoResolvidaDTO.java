package br.com.cactusdigital.erp.fiscal.client.dto;

import java.math.BigDecimal;

/** Subconjunto do {@code ResolverTributacaoResponse} (cadastro-base): CFOP e ICMS da célula grupo × operação × UF. */
public record TributacaoResolvidaDTO(Integer cfopCodigo, Icms icms) {

    /** Enums chegam pelo nome da constante ({@code CST_10}, {@code CSOSN_101}, {@code MARGEM_VALOR_AGREGADO}). */
    public record Icms(
            String cstIcms,
            String csosn,
            BigDecimal aliquota,
            BigDecimal porcentoBaseCalculo,
            BigDecimal mva,
            String modalidadeBaseCalculoSt,
            BigDecimal porcentoBaseCalculoSt,
            BigDecimal aliquotaIcmsSt,
            BigDecimal aliquotaInternaDestino,
            BigDecimal percentualFcpDestino) {
    }
}
