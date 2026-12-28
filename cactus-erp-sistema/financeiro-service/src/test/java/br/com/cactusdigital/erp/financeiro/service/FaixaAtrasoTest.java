package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.financeiro.dto.FaixaAtrasoResponse;
import br.com.cactusdigital.erp.financeiro.dto.TituloEmAbertoResponse;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class FaixaAtrasoTest {

    private static TituloEmAbertoResponse titulo(int diasAtraso) {
        return new TituloEmAbertoResponse(1L, 1L, null, null, null, null, "ABERTA", diasAtraso,
                BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN);
    }

    @Test
    void cadaTituloCaiEmUmaUnicaFaixaNosLimites() {
        List<FaixaAtrasoResponse> faixas = TitulosEmAbertoService.agruparPorFaixa(
                List.of(titulo(0), titulo(1), titulo(30), titulo(31), titulo(60), titulo(61), titulo(90), titulo(91)));
        assertThat(faixas).extracting(FaixaAtrasoResponse::quantidade).containsExactly(1L, 2L, 2L, 2L, 1L);
        assertThat(faixas.get(1).valorSaldo()).isEqualByComparingTo("20");
    }
}
