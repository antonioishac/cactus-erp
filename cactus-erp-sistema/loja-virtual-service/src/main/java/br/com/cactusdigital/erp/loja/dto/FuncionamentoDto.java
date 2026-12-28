package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.Turno;
import jakarta.validation.constraints.Size;
import java.util.List;

public record FuncionamentoDto(boolean fechadaAgora, @Size(max = 30) List<Turno> turnos) {
}
