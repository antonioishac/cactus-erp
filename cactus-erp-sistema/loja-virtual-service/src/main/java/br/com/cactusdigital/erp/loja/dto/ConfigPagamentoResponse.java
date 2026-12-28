package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;

public record ConfigPagamentoResponse(
        Long lojaId,
        int parcelasMax,
        int parcelasSemJuros,
        BigDecimal jurosMensalPercent,
        BigDecimal parcelaMinima,
        int pixExpiracaoMinutos,
        int boletoVencimentoDias,
        BigDecimal antifraudeValorAnalise,
        BigDecimal antifraudeValorRecusa,
        boolean pixAtivo, boolean cartaoAtivo, boolean boletoAtivo, boolean naEntregaAtivo) {
}
