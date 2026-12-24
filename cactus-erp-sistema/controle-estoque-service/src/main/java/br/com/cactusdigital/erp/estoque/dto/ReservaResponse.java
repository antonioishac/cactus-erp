package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.OrigemReserva;
import br.com.cactusdigital.erp.estoque.entity.SituacaoReserva;
import java.math.BigDecimal;
import java.time.Instant;

public record ReservaResponse(Long id, OrigemReserva origemTipo, Long origemId, Long produtoId, Long depositoId,
        BigDecimal quantidade, BigDecimal quantidadeConsumida, BigDecimal quantidadePendente, SituacaoReserva situacao,
        Instant expiraEm) {
}
