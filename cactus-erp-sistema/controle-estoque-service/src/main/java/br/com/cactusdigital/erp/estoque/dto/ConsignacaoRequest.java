package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ConsignacaoRequest(
        @NotNull TipoConsignacao tipo,
        @NotNull Long produtoId,
        @NotNull Long depositoId,
        @NotBlank @Size(max = 150) String parceiroNome,
        @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
        @DecimalMin("0") BigDecimal valorUnitario,
        @Size(max = 200) String observacao) {
}
