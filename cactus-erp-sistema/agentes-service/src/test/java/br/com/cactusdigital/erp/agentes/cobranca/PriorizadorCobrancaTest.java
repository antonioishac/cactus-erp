package br.com.cactusdigital.erp.agentes.cobranca;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.TituloReceber;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PriorizadorCobrancaTest {

    private static TituloReceber t(long cliente, String situacao, boolean vencido, int dias, String valor) {
        return new TituloReceber(1L, cliente, situacao, vencido, dias, new BigDecimal(valor), new BigDecimal(valor));
    }

    @Test
    void ignoraTituloPagoCanceladoOuAindaNoPrazo() {
        var r = PriorizadorCobranca.priorizar(List.of(
                t(1, "PAGA", true, 30, "100"), t(2, "CANCELADA", true, 30, "100"), t(3, "ABERTA", false, 0, "100")), 10);

        assertThat(r).isEmpty();
    }

    @Test
    void somaOsTitulosDoMesmoClienteEPegaOMaiorAtraso() {
        var r = PriorizadorCobranca.priorizar(List.of(t(1, "ABERTA", true, 10, "100"), t(1, "PARCIAL", true, 40, "50")), 10);

        assertThat(r).singleElement().satisfies(d -> {
            assertThat(d.titulos()).isEqualTo(2);
            assertThat(d.valorAtualizado()).isEqualByComparingTo("150");
            assertThat(d.maiorAtrasoDias()).isEqualTo(40);
        });
    }

    @Test
    void valorMaiorEAtrasoLongoPassamNaFrente() {
        var r = PriorizadorCobranca.priorizar(List.of(
                t(1, "ABERTA", true, 5, "1000"),     // 1000 * (1+5/30)  = 1166
                t(2, "ABERTA", true, 60, "500"),     // 500 * 3          = 1500
                t(3, "ABERTA", true, 200, "100")), 10); // 100 * 4 (teto) = 400

        assertThat(r).extracting(PriorizadorCobranca.DevedorEmAtraso::clienteId).containsExactly(2L, 1L, 3L);
    }

    @Test
    void respeitaOLimite() {
        var r = PriorizadorCobranca.priorizar(List.of(t(1, "ABERTA", true, 1, "10"), t(2, "ABERTA", true, 1, "20"), t(3, "ABERTA", true, 1, "30")), 2);

        assertThat(r).hasSize(2);
        assertThat(r.get(0).clienteId()).isEqualTo(3L);
    }
}
