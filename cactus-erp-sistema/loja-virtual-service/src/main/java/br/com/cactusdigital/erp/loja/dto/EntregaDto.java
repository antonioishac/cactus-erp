package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.BairroEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** @param somenteBairro com bairros cadastrados, desliga as opções por CEP (fica só bairro e retirada) */
public record EntregaDto(
        @DecimalMin("0") BigDecimal pedidoMinimo,
        @Min(1) @Max(10080) Integer tempoEntregaMin,
        @Min(1) @Max(10080) Integer tempoRetiradaMin,
        boolean somenteBairro,
        @Size(max = 300) List<@NotNull @Valid BairroEntrega> bairros) {
}
