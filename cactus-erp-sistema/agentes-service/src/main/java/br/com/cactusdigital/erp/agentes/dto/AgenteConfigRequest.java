package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record AgenteConfigRequest(
        @NotNull Boolean ativo,
        @NotNull PoliticaAgente politica,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal confiancaMinima,
        PerfilModelo perfilModelo) {
}
