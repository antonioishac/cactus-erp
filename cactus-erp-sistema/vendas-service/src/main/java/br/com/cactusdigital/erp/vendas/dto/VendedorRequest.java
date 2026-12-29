package br.com.cactusdigital.erp.vendas.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record VendedorRequest(
        @NotNull Long colaboradorId,
        Long usuarioId,
        Long comissaoPerfilId,
        BigDecimal comissaoPercentual,
        BigDecimal metaVenda,
        @jakarta.validation.constraints.DecimalMin("0") @jakarta.validation.constraints.DecimalMax("100") BigDecimal alcadaDesconto,
        @NotNull Situacao situacao) {
}
