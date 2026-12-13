package br.com.cactusdigital.erp.bi.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PeriodoVariacaoTest {

    @Test
    void periodoAnteriorTemMesmaDuracaoETerminaNaVesperaDoInicio() {
        PeriodoResponse anterior = PeriodoResponse.validado(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)).anterior();

        assertThat(anterior.inicio()).isEqualTo(LocalDate.of(2026, 1, 29));
        assertThat(anterior.fim()).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    void periodoDeUmDiaTemAnteriorDeUmDia() {
        PeriodoResponse anterior = PeriodoResponse.validado(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 10)).anterior();

        assertThat(anterior).isEqualTo(new PeriodoResponse(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 9)));
    }

    @Test
    void periodoInvertidoEhRejeitado() {
        assertThatThrownBy(() -> PeriodoResponse.validado(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 9)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void variacaoCalculaAbsolutaEPercentual() {
        Variacao crescimento = Variacao.de(new BigDecimal("150"), new BigDecimal("100"));
        Variacao queda = Variacao.de(new BigDecimal("75"), new BigDecimal("100"));

        assertThat(crescimento.absoluta()).isEqualByComparingTo("50");
        assertThat(crescimento.percentual()).isEqualByComparingTo("50.00");
        assertThat(queda.absoluta()).isEqualByComparingTo("-25");
        assertThat(queda.percentual()).isEqualByComparingTo("-25.00");
    }

    @Test
    void variacaoSobreBaseZeroNaoTemPercentual() {
        Variacao variacao = Variacao.de(new BigDecimal("80"), BigDecimal.ZERO);

        assertThat(variacao.absoluta()).isEqualByComparingTo("80");
        assertThat(variacao.percentual()).isNull();
    }
}
