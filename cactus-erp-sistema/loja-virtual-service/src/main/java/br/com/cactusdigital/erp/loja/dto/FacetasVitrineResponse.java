package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/** O que há para filtrar na categoria/busca atual; {@code total} conta produtos, não variantes. */
public record FacetasVitrineResponse(BigDecimal precoMinimo, BigDecimal precoMaximo, List<Atributo> atributos) {

    public record Atributo(String nome, List<Valor> valores) {
    }

    public record Valor(String valor, long total) {
    }
}
