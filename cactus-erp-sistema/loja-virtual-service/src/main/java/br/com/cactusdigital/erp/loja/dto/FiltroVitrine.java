package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Filtros da vitrine. Preço, disponibilidade e atributos valem para a mesma variante (ex.: "M azul em estoque
 * até R$ 100"). {@code atributos}: nome → valores aceitos.
 */
public record FiltroVitrine(
        Long categoriaId, String busca, BigDecimal precoMinimo, BigDecimal precoMaximo, boolean somenteDisponiveis,
        Map<String, List<String>> atributos, Ordem ordem) {

    public enum Ordem { NOME, MENOR_PRECO, MAIOR_PRECO }
}
