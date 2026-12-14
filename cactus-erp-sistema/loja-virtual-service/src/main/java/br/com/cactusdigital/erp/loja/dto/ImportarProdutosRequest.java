package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ImportarProdutosRequest(
        @NotNull Long categoriaId,
        @NotEmpty @Size(max = 100) List<@NotNull Long> produtoIds) {}
