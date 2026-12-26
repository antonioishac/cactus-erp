package br.com.cactusdigital.erp.mobile.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ConcluirTarefaRequest(
        @Size(max = 60) String codigoLido,
        @DecimalMin("0") @Digits(integer = 12, fraction = 3) BigDecimal quantidade,
        @Size(max = 500) String observacao,
        @Size(max = 2_000_000) String fotoBase64) {
}
