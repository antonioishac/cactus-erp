package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.RegraPrecoOpcao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

/** Mesmo formato na escrita (painel) e na leitura (painel e vitrine). Sem {@code id} = novo. */
public record GrupoOpcaoDto(
        Long id,
        @NotBlank @Size(max = 80) String nome,
        @Min(0) int minEscolhas,
        @Min(1) int maxEscolhas,
        @NotNull RegraPrecoOpcao regraPreco,
        @NotEmpty @Size(max = 60) List<@Valid Opcao> opcoes) {

    public record Opcao(
            Long id,
            @NotBlank @Size(max = 80) String nome,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal preco,
            boolean ativa) {
    }
}
