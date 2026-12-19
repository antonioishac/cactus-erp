package br.com.cactusdigital.erp.agentes.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record LoteRequest(@NotEmpty @Size(max = 200) List<Long> ids) {
}
