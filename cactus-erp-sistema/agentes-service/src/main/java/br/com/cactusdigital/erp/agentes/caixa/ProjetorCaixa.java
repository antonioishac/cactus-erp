package br.com.cactusdigital.erp.agentes.caixa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Aritmética do risco de caixa (sem IA): saldo de hoje + o fluxo projetado dos títulos em aberto, dia a dia. Devolve o
 * primeiro dia em que o saldo previsto fica negativo e o pior ponto do período.
 */
public final class ProjetorCaixa {

    private ProjetorCaixa() {
    }

    public record Risco(LocalDate primeiroDiaNegativo, BigDecimal saldoNesseDia, LocalDate piorDia, BigDecimal piorSaldo,
            BigDecimal saldoInicial) {
    }

    /**
     * @param saldoInicial saldo consolidado das contas hoje
     * @param fluxo períodos em ordem cronológica; {@code saldoPeriodo} é entrada menos saída do dia (títulos em aberto)
     */
    public static Optional<Risco> avaliar(BigDecimal saldoInicial, List<FinanceiroClient.PeriodoFluxo> fluxo) {
        BigDecimal saldo = saldoInicial;
        LocalDate primeiro = null;
        BigDecimal saldoPrimeiro = null;
        LocalDate pior = null;
        BigDecimal piorSaldo = null;
        for (FinanceiroClient.PeriodoFluxo p : fluxo) {
            saldo = saldo.add(p.saldoPeriodo() != null ? p.saldoPeriodo() : BigDecimal.ZERO);
            if (piorSaldo == null || saldo.compareTo(piorSaldo) < 0) {
                piorSaldo = saldo;
                pior = p.periodo();
            }
            if (primeiro == null && saldo.signum() < 0) {
                primeiro = p.periodo();
                saldoPrimeiro = saldo;
            }
        }
        if (primeiro == null) {
            return Optional.empty();
        }
        return Optional.of(new Risco(primeiro, saldoPrimeiro, pior, piorSaldo, saldoInicial));
    }
}
