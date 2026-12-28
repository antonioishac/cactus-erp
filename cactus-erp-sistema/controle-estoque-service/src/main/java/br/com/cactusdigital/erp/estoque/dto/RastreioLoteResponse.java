package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Rastreio de um lote: saldo, movimentos até a venda e insumos das ordens de produção que o geraram. */
public record RastreioLoteResponse(Long loteId, String codigo, Long produtoId, LocalDate dataValidade,
        List<Saldo> saldos, List<Insumo> insumos, List<Movimento> movimentos) {

    public record Saldo(String deposito, BigDecimal quantidade) {
    }

    /** Consumo líquido (baixas menos estornos) na ordem; {@code loteId} nulo quando o insumo não tem lote. */
    public record Insumo(String ordem, Long produtoId, Long loteId, String loteCodigo, BigDecimal quantidade) {
    }

    public record Movimento(Instant data, String tipo, String origem, Long origemId, String deposito,
            BigDecimal quantidade, String observacao) {
    }
}
