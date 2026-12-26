package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.service.SugestaoEncalhe;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Saldo de um lote num depósito; {@code diasParaVencer} negativo = vencido; {@code valorEmRisco} nulo sem CUSTO_CONSULTAR. */
public record VencimentoLoteResponse(
        Long loteId,
        String codigo,
        Long produtoId,
        String produtoNome,
        Long depositoId,
        String depositoNome,
        LocalDate dataValidade,
        long diasParaVencer,
        BigDecimal quantidade,
        BigDecimal valorEmRisco,
        SugestaoEncalhe.Acao sugestao,
        String motivo) {
}
