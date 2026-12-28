package br.com.cactusdigital.erp.os.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;

/**
 * Tudo opcional. {@code depositoId} é obrigatório se a OS tem peças. {@code faturar=false} (ex: garantia) só baixa o
 * estoque. Vencimento padrão hoje; as demais parcelas vencem de mês em mês.
 */
public record EncerrarOsRequest(
        Long depositoId,
        Boolean faturar,
        LocalDate primeiroVencimento,
        @Min(1) @Max(60) Integer parcelas) {
}
