package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record FichaRequest(
        @NotNull Long empresaId,
        @NotNull Long produtoId,
        @NotBlank @Size(max = 150) String descricao,
        @NotNull TipoFicha tipo,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6) BigDecimal rendimento,
        LocalDate vigenciaInicio,
        LocalDate vigenciaFim,
        @Size(max = 1000) String observacao,
        Situacao situacao,
        @NotEmpty @Size(max = 200) List<@Valid @NotNull FichaItemRequest> itens,
        @Size(max = 50) List<@Valid @NotNull OperacaoDto> operacoes) {
}
