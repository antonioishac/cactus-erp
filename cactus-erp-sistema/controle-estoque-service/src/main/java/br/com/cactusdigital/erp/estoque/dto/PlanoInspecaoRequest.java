package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PlanoInspecaoRequest(@NotNull Long empresaId, @NotNull Long produtoId, @NotBlank @Size(max = 1000) String instrucoes,
        boolean inspecionarProducao, boolean inspecionarCompra, boolean ativo) {
}
