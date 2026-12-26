package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.TipoEndereco;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record EnderecoRequest(
        @NotNull Long depositoId,
        @NotBlank @Size(max = 10) String rua,
        @NotBlank @Size(max = 10) String predio,
        @NotBlank @Size(max = 10) String nivel,
        @NotBlank @Size(max = 10) String posicao,
        @NotNull TipoEndereco tipo,
        @Positive BigDecimal capacidade,
        Boolean ativo) {
}
