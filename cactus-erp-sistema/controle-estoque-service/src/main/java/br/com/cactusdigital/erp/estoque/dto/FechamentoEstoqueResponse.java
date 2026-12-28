package br.com.cactusdigital.erp.estoque.dto;

import java.time.Instant;
import java.time.LocalDate;

public record FechamentoEstoqueResponse(Long id, Long empresaId, LocalDate dataLimite, String observacao,
        Instant dataCriacao, String criadoPor) {
}
