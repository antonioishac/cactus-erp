package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Instant;

/** {@code contadoEm}: momento da leitura quando o envio é posterior (coletor sem rede); vazio = agora. */
public record InventarioFisicoContagemRequest(@NotNull @PositiveOrZero BigDecimal quantidadeContada, Instant contadoEm) {

    public InventarioFisicoContagemRequest(BigDecimal quantidadeContada) {
        this(quantidadeContada, null);
    }
}
