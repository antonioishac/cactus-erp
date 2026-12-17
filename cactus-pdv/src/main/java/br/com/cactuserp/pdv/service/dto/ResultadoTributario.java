package br.com.cactuserp.pdv.service.dto;

import java.math.BigDecimal;

/**
 * Resultado do cálculo tributário de um item de venda — ver
 * {@code CalculoTributarioService}.
 *
 * <p>Objeto de transporte imutável (Single Responsibility: só carrega
 * dados, não tem comportamento). Os valores aqui são atribuídos 1:1 aos
 * campos correspondentes de {@code PdvVendaDetalhe}.
 */
public record ResultadoTributario(BigDecimal valorBaseIcms, BigDecimal taxaIcms, BigDecimal valorIcms, BigDecimal taxaPis, BigDecimal valorPis, BigDecimal taxaCofins, BigDecimal valorCofins, BigDecimal taxaIssqn, BigDecimal valorIssqn) {

    /** Soma ICMS + PIS + COFINS + ISSQN — usado pra conferência rápida. */
    public BigDecimal getValorTotalTributos() {
        return valorIcms.add(valorPis).add(valorCofins).add(valorIssqn);
    }
}
