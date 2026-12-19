package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AgenteEmpresaRequest(
        @NotNull Boolean iaHabilitada,
        @NotNull PerfilModelo perfilPadrao,
        @Min(0) Long limiteMensalTokens) {
}
