package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record EventoPendenteResponse(
        Long id,
        Long empresaId,
        EventoContabil evento,
        Long origemId,
        BigDecimal valor,
        LocalDate dataLancamento,
        String numeroDocumento,
        String motivo,
        int tentativas,
        Instant dataAtualizacao) {
}
