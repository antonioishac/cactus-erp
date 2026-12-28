package br.com.cactusdigital.erp.os.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OsContratoResponse(Long id, Long empresaId, Long clienteId, Long colaboradorId, Long osStatusId,
        String descricao, BigDecimal valor, int intervaloMeses, LocalDate proximaData, boolean ativo) {
}
