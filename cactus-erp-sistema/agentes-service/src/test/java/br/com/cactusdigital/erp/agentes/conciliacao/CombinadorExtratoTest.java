package br.com.cactusdigital.erp.agentes.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.conciliacao.CombinadorExtrato.ItemExtrato;
import br.com.cactusdigital.erp.agentes.conciliacao.CombinadorExtrato.Movimento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CombinadorExtratoTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);
    private static final BigDecimal MINIMA = new BigDecimal("0.60");

    private static ItemExtrato item(long id, LocalDate data, String historico, String valor) {
        return new ItemExtrato(id, data, historico, new BigDecimal(valor));
    }

    private static Movimento mov(long id, boolean credito, LocalDate data, String historico, String valor) {
        return new Movimento(id, credito, data, historico, new BigDecimal(valor));
    }

    @Test
    void valorExatoMesmaDataEDocumentoEmComumPontuaoTotal() {
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "PIX RECEBIDO NF 004567 PADARIA SOL", "150.00")),
                List.of(mov(10, true, DIA, "Recebimento NF 4567 Padaria Sol", "150.00")), 5, MINIMA);

        assertThat(c).hasSize(1);
        assertThat(c.get(0).pontuacao()).isEqualByComparingTo("1.000");
        assertThat(c.get(0).documentoEmComum()).isTrue();
        assertThat(c.get(0).justificativa()).contains("mesma data").contains("documento em comum");
    }

    @Test
    void direcaoOuValorDiferenteNaoCasa() {
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "TARIFA", "-35.00")),
                List.of(mov(10, true, DIA, "TARIFA", "35.00"), mov(11, false, DIA, "TARIFA", "35.10")), 5, MINIMA);

        assertThat(c).isEmpty();
    }

    @Test
    void dataForaDaToleranciaNaoCasa() {
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "X", "80.00")),
                List.of(mov(10, true, DIA.plusDays(6), "X", "80.00")), 5, MINIMA);

        assertThat(c).isEmpty();
    }

    @Test
    void dataMaisPertaEDescricaoParecidaGanham() {
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "PIX JOAO SILVA", "200.00")),
                List.of(mov(10, true, DIA.plusDays(4), "Maria Souza", "200.00"), mov(11, true, DIA.plusDays(1), "Venda Joao Silva", "200.00")),
                5, MINIMA);

        assertThat(c).hasSize(2);
        assertThat(c.get(0).movimento().id()).isEqualTo(11L);
        assertThat(c.get(0).pontuacao()).isGreaterThan(c.get(1).pontuacao());
    }

    @Test
    void palavrasGenericasDeBancoNaoContamComoSemelhanca() {
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "PIX RECEBIDO", "50.00")),
                List.of(mov(10, true, DIA, "PIX RECEBIDO", "50.00")), 5, MINIMA);

        assertThat(c.get(0).pontuacaoTexto()).isEqualByComparingTo("0.000");
        assertThat(c.get(0).justificativa()).contains("sem relação");
    }

    @Test
    void abaixoDaPontuacaoMinimaNaoVira() {
        // valor 0,55 + data no limite (5 dias ~0,042) + texto 0 = ~0,59 < 0,60
        var c = CombinadorExtrato.candidatos(List.of(item(1, DIA, "A", "10.00")),
                List.of(mov(10, true, DIA.plusDays(5), "B", "10.00")), 5, MINIMA);

        assertThat(c).isEmpty();
    }
}
