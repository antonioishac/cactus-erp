package br.com.cactusdigital.erp.agentes.dto;

import jakarta.validation.constraints.Size;

public record DecisaoRequest(@Size(max = 500) String motivo) {
}
