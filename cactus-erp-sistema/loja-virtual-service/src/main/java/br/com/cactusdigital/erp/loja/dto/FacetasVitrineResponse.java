package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * O que há para filtrar no "universo" atual (categorias + busca; os demais filtros não escondem opções). Todos os
 * {@code total} contam produtos, não variantes. {@code categorias} acumula as subcategorias na categoria-pai;
 * {@code notas}: produtos com média ≥ N estrelas (4, 3, 2, 1).
 */
public record FacetasVitrineResponse(
        BigDecimal precoMinimo, BigDecimal precoMaximo, List<Atributo> atributos,
        long totalProdutos, List<Categoria> categorias, List<Valor> marcas, List<Nota> notas,
        long emPromocao, long freteGratis, long disponiveis) {

    public record Atributo(String nome, List<Valor> valores) {
    }

    public record Valor(String valor, long total) {
    }

    public record Categoria(Long id, String nome, long total) {
    }

    public record Nota(int estrelasOuMais, long total) {
    }
}
