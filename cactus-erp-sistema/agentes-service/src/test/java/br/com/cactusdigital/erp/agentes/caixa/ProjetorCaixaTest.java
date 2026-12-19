package br.com.cactusdigital.erp.agentes.caixa;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProjetorCaixaTest {

    static final LocalDate D1 = LocalDate.of(2026, 12, 21);

    private static FinanceiroClient.PeriodoFluxo dia(int dias, String saldoPeriodo) {
        return new FinanceiroClient.PeriodoFluxo(D1.plusDays(dias), null, null, new BigDecimal(saldoPeriodo), null);
    }

    @Test
    void saldoQueNuncaFicaNegativoNaoGeraRisco() {
        assertThat(ProjetorCaixa.avaliar(new BigDecimal("1000"), List.of(dia(0, "-300"), dia(1, "200"), dia(2, "-500")))).isEmpty();
    }

    @Test
    void achaOPrimeiroDiaNegativoEOPiorPonto() {
        var risco = ProjetorCaixa.avaliar(new BigDecimal("1000"),
                List.of(dia(0, "-400"), dia(1, "-700"), dia(2, "300"), dia(3, "-900"))).orElseThrow();

        assertThat(risco.primeiroDiaNegativo()).isEqualTo(D1.plusDays(1));
        assertThat(risco.saldoNesseDia()).isEqualByComparingTo("-100");
        assertThat(risco.piorDia()).isEqualTo(D1.plusDays(3));
        assertThat(risco.piorSaldo()).isEqualByComparingTo("-700");
    }

    @Test
    void semFluxoELogoSemRisco() {
        assertThat(ProjetorCaixa.avaliar(new BigDecimal("50"), List.of())).isEmpty();
    }

    @Test
    void caixaJaNegativoHojeAvisaNoPrimeiroDiaDoFluxo() {
        var risco = ProjetorCaixa.avaliar(new BigDecimal("-10"), List.of(dia(0, "5"))).orElseThrow();

        assertThat(risco.primeiroDiaNegativo()).isEqualTo(D1);
    }
}
