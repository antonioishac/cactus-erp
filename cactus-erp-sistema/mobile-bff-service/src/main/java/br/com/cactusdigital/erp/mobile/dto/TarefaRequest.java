package br.com.cactusdigital.erp.mobile.dto;

import br.com.cactusdigital.erp.mobile.entity.Tarefa;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;

public record TarefaRequest(
        @NotNull Tarefa.Tipo tipo,
        @NotBlank @Size(max = 160) String titulo,
        @Size(max = 500) String instrucao,
        @Size(max = 8) List<@NotBlank @Size(max = 60) String> codigos,
        Long responsavelId,
        @Size(max = 120) String responsavelNome,
        LocalDate prazo) {
}
