package br.com.cactusdigital.erp.mobile.dto;

import br.com.cactusdigital.erp.mobile.entity.CategoriaAviso;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import java.util.Set;

/** Silêncio desligado quando início ou fim são nulos. {@code agruparMinutos} = intervalo mínimo entre avisos. */
public record PreferenciaPush(
        @NotNull Set<CategoriaAviso> desligadas,
        @JsonFormat(pattern = "HH:mm") LocalTime silencioInicio,
        @JsonFormat(pattern = "HH:mm") LocalTime silencioFim,
        @Min(0) @Max(1440) int agruparMinutos) {}
