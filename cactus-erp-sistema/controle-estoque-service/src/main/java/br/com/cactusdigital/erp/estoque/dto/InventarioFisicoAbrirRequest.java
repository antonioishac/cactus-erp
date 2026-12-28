package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;

/** Abrir gera automaticamente um {@code InventarioFisicoItem} por produto com saldo no
 * depósito, com {@code quantidadeSistema} = saldo no momento da abertura.
 * Os três últimos campos (opcionais, combináveis) fazem o inventário cíclico. */
public record InventarioFisicoAbrirRequest(
        @NotNull Long empresaId,
        @NotNull Long depositoId,
        @NotNull TipoInventario tipo,
        List<@Pattern(regexp = "[ABC]") String> classes,
        List<Long> enderecoIds,
        @Positive Integer semContagemHaDias,
        List<Long> produtoIds) {
}
