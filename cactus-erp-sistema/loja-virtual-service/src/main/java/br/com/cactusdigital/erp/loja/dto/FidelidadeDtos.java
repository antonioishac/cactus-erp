package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class FidelidadeDtos {

    private FidelidadeDtos() {}

    public record Programa(
            boolean pontosAtivo,
            @NotNull @DecimalMin("0") @DecimalMax("1000") BigDecimal pontosPorReal,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal valorPonto,
            @Min(1) int resgateMinimo,
            boolean selosAtivo,
            @Min(2) @Max(100) int selosNecessarios,
            @NotNull @DecimalMin("0") BigDecimal seloPedidoMinimo,
            @NotNull @DecimalMin("0") BigDecimal seloPremio,
            boolean cashbackAtivo,
            @NotNull @DecimalMin("0") @DecimalMax("50") BigDecimal cashbackPercentual,
            boolean indicacaoAtivo,
            @NotNull @DecimalMin("0") BigDecimal indicacaoBonusIndicador,
            @NotNull @DecimalMin("0") BigDecimal indicacaoBonusIndicado,
            @NotNull @DecimalMin("0") BigDecimal indicacaoPedidoMinimo,
            @Min(0) int indicacaoMaximo,
            @Min(1) @Max(100) int usoMaximoPercentual) {

        public boolean algumAtivo() {
            return pontosAtivo || selosAtivo || cashbackAtivo || indicacaoAtivo;
        }
    }

    public record Lancamento(String carteira, BigDecimal valor, String descricao, Long pedidoId, Instant criadoEm) {}

    /** Carteira do comprador da sessão. */
    public record Saldo(Programa programa, long pontos, int selos, BigDecimal credito, String codigoIndicacao,
            List<Lancamento> extrato) {}

    public record Resgate(@Min(1) long pontos) {}

    public record Conta(Long clienteId, String nome, String email, long pontos, int selos, BigDecimal credito) {}
}
