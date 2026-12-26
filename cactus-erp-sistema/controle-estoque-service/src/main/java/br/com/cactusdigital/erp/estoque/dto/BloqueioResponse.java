package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.MotivoBloqueio;
import br.com.cactusdigital.erp.estoque.entity.SituacaoBloqueio;

import java.math.BigDecimal;
import java.time.Instant;

public record BloqueioResponse(
        Long id,
        Long produtoId,
        Long depositoId,
        MotivoBloqueio motivo,
        String observacao,
        BigDecimal quantidade,
        BigDecimal quantidadeLiberada,
        BigDecimal quantidadeDescartada,
        BigDecimal quantidadePendente,
        SituacaoBloqueio situacao,
        Instant dataCriacao) {
}
