package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record SeparacaoResponse(
        Long vendaId,
        LocalDate dataVenda,
        Long clienteId,
        LocalDateTime concluidaEm,
        List<Item> itens) {

    public record Item(Long itemId, Long produtoId, Long depositoId, BigDecimal quantidade, BigDecimal quantidadeConferida) {
    }
}
