package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Filtros da vitrine. Preço, disponibilidade, promoção e atributos valem para a mesma variante (ex.: "M azul em
 * estoque até R$ 100"). {@code atributos}: nome → valores aceitos. {@code categorias} inclui as subcategorias.
 * {@code somenteFreteGratis}: o produto (pelo menor preço) já atinge o limite de frete grátis da loja.
 */
public record FiltroVitrine(
        List<Long> categorias, String busca, BigDecimal precoMinimo, BigDecimal precoMaximo, boolean somenteDisponiveis,
        Map<String, List<String>> atributos, Ordem ordem, List<String> marcas, Integer notaMinima,
        boolean somentePromocao, boolean somenteFreteGratis) {

    public enum Ordem { RELEVANCIA, NOME, MENOR_PRECO, MAIOR_PRECO, MAIS_VENDIDOS, MELHOR_AVALIADOS, LANCAMENTOS, MAIOR_DESCONTO }

    /** Só categorias e busca — o que define o "universo" das facetas. */
    public static FiltroVitrine universo(List<Long> categorias, String busca) {
        return new FiltroVitrine(categorias, busca, null, null, false, Map.of(), Ordem.RELEVANCIA, List.of(), null, false, false);
    }
}
