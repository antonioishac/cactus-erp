package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * {@code depositoId} vale para todos os itens sem depósito próprio em {@code itens}. {@code parcelas} nulo usa as
 * duplicatas do XML. Os booleanos nulos significam {@code true}, exceto {@code aceitarDivergencias}.
 */
public record ConfirmarImportacaoNfeRequest(
        @NotNull Long depositoId,
        @NotNull LocalDate dataRecebimento,
        List<@Valid ItemDeposito> itens,
        Boolean gerarContasPagar,
        List<@Valid Parcela> parcelas,
        Boolean incluirIpiNoCusto,
        Boolean incluirStNoCusto,
        Boolean atualizarPrecoCompra,
        Boolean aceitarDivergencias) {

    public record ItemDeposito(@NotNull Long itemId, @NotNull Long depositoId) {
    }

    public record Parcela(@NotNull LocalDate dataVencimento, @NotNull @DecimalMin("0.01") BigDecimal valor) {
    }
}
