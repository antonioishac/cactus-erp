package br.com.cactusdigital.erp.cadastro.dto;

import java.math.BigDecimal;
import java.util.List;

/** {@code total} é o número de produtos com preço alterado; {@code itens} é uma amostra de até 200. */
public record ReajustePrecoResponse(int total, boolean aplicado, List<Item> itens) {

    public record Item(Long produtoId, String nome, BigDecimal precoAtual, BigDecimal precoNovo) {
    }
}
