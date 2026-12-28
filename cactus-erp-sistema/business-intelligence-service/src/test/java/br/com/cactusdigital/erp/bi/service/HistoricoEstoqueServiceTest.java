package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.bi.entity.EstoqueDiario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class HistoricoEstoqueServiceTest {

    @Test
    void giroDoMesIgnoraDiaSemValor() {
        var resposta = HistoricoEstoqueService.montar(List.of(
                dia("2026-11-30", null, "50"),
                dia("2026-12-01", "100", "30"),
                dia("2026-12-02", "300", "70")));

        assertThat(resposta.meses().get(0).giro()).isNull();
        assertThat(resposta.meses().get(1).giro()).isEqualByComparingTo("0.50");
        assertThat(resposta.meses().get(1).diasComValor()).isEqualTo(2);
    }

    private static EstoqueDiario dia(String data, String valor, String cmv) {
        return EstoqueDiario.builder().empresaId(1L).dataReferencia(LocalDate.parse(data))
                .valorEstoque(valor == null ? null : new BigDecimal(valor)).cmv(new BigDecimal(cmv)).build();
    }
}
