package br.com.cactusdigital.erp.loja.dto;

import java.util.List;

/** {@code semVinculo} traz o SKU e o motivo de cada variante que continuou sem produto do ERP. */
public record VinculoEmLoteResponse(int vinculadas, List<SemVinculo> semVinculo) {

    public record SemVinculo(String sku, String motivo) {
    }
}
