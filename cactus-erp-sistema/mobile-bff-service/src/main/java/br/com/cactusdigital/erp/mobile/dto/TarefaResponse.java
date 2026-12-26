package br.com.cactusdigital.erp.mobile.dto;

import br.com.cactusdigital.erp.mobile.entity.Tarefa;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record TarefaResponse(Long id, Tarefa.Tipo tipo, Tarefa.Status status, String titulo, String instrucao,
        boolean exigeCodigo, Long responsavelId, String responsavelNome, LocalDate prazo, String codigoLido,
        BigDecimal quantidade, String observacao, Instant concluidaEm, boolean temFoto) {
}
