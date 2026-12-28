package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TransformacaoResponse(Long id, Long depositoId, Long produtoId, BigDecimal quantidade,
        BigDecimal custoTotal, String observacao, Instant data, List<Item> itens) {

    public record Item(Long produtoId, BigDecimal quantidade, BigDecimal custoUnitario) {
    }
}
