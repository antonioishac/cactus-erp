package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Troca só o preço de venda do produto (usado pelo agente de preço quando o usuário aceita a sugestão). */
public record PrecoVendaRequest(
        @NotNull @DecimalMin(value = "0.01", message = "O preço de venda deve ser maior que zero")
        @Digits(integer = 12, fraction = 6) BigDecimal valorVenda) {
}
