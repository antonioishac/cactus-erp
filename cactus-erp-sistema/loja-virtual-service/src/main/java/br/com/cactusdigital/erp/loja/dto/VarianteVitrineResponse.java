package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/** Variante exposta ao comprador: sem NCM/CSOSN/GTIN nem quantidades de estoque, só se há disponibilidade. */
public record VarianteVitrineResponse(
        Long id,
        String sku,
        BigDecimal precoVenda,
        BigDecimal precoPromocional,
        BigDecimal pesoKg,
        boolean disponivel,
        List<ValorAtributoResponse> atributos) {
}
