package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.common.text.Moeda;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Chamado pela loja virtual quando um pedido é pago (modo canal). */
public record GerarContaReceberPedidoLojaRequest(
        @NotNull Long pedidoId,
        @NotNull Long empresaId,
        @NotNull Long clienteId,
        @NotNull LocalDate dataEmissao,
        @NotNull LocalDate dataVencimento,
        @NotNull @DecimalMin("0.000001") BigDecimal valor) {

    public GerarContaReceberPedidoLojaRequest {
        valor = Moeda.centavos(valor);
    }
}
