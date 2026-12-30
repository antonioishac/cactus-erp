package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.service.OfertaPdvService.Linha;
import br.com.cactuserp.pdv.service.OfertaPdvService.Oferta;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OfertaPdvServiceTest {

    private static Oferta levePague(int leve, int pague) {
        return new Oferta("LxPy", "LEVE_PAGUE", List.of(), null, null, null, null, null, pague, Map.of(1L, leve));
    }

    private static Linha linha(long id, long produto, String qtd, String unitario) {
        return new Linha(id, produto, new BigDecimal(qtd), new BigDecimal(unitario));
    }

    private static PdvVendaDetalhe item(String unitario, String opcoes, String texto) {
        var d = new PdvVendaDetalhe();
        d.setQuantidade(BigDecimal.ONE);
        d.setValorUnitario(new BigDecimal(unitario));
        d.setValorOpcoes(new BigDecimal(opcoes));
        d.setTextoOpcoes(texto);
        return d;
    }

    @Test
    void linhaComAdicionaisParticipaSoPeloPrecoBase() {
        assertThat(OfertaPdvService.linhaDe(item("13.00", "3.00", "+ bacon"), 1L).valorUnitario())
                .isEqualByComparingTo("10.00");
        assertThat(OfertaPdvService.linhaDe(item("10.00", "0", "sem cebola"), 1L).valorUnitario())
                .isEqualByComparingTo("10.00");
    }

    @Test
    void linhaDeOrcamentoMantemOPrecoAprovado() {
        assertThat(OfertaPdvService.linhaDe(item("10.00", "0", "Orçamento 7"), 1L)).isNull();
    }

    @Test
    void levePagueContaLinhasDoMesmoProdutoERateiaEmCentavos() {
        var descontos = OfertaPdvService.calcular(List.of(levePague(3, 2)),
                List.of(linha(10, 1, "2", "10.00"), linha(11, 1, "5", "10.00")));

        assertThat(descontos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("20.00");
        assertThat(descontos.get(10L)).isEqualByComparingTo("5.71");
        assertThat(descontos.get(11L)).isEqualByComparingTo("14.29");
    }

    @Test
    void semQuantidadeSuficienteNaoHaDesconto() {
        assertThat(OfertaPdvService.calcular(List.of(levePague(3, 2)), List.of(linha(10, 1, "2", "10.00")))).isEmpty();
    }

    @Test
    void comboDeMaiorGanhoLevaOItemPrimeiro() {
        var combo = new Oferta("Lanche", "COMBO", List.of(), null, null, null, null, new BigDecimal("15.00"), 0,
                Map.of(1L, 1, 2L, 1));
        var descontos = OfertaPdvService.calcular(List.of(levePague(2, 1), combo),
                List.of(linha(10, 1, "2", "12.00"), linha(11, 2, "1", "8.00")));

        // leve 2 pague 1 abate 12; o combo abateria 5 e fica sem o item
        assertThat(descontos).containsOnlyKeys(10L);
        assertThat(descontos.get(10L)).isEqualByComparingTo("12.00");
        var nomes = new java.util.HashMap<Long, String>();
        OfertaPdvService.calcular(List.of(levePague(2, 1), combo),
                List.of(linha(10, 1, "2", "12.00"), linha(11, 2, "1", "8.00")), nomes);
        assertThat(nomes).containsOnlyKeys(10L);
    }

    @Test
    void janelaQueViraANoiteContaNoDiaEmQueComecou() {
        var sexta = new Oferta("Noite", "COMBO", List.of(5), LocalTime.of(22, 0), LocalTime.of(2, 0), null, null,
                BigDecimal.ONE, 0, Map.of(1L, 2));

        assertThat(sexta.vigente(LocalDateTime.of(2026, 1, 3, 1, 0))).isTrue(); // sábado de madrugada
        assertThat(sexta.vigente(LocalDateTime.of(2026, 1, 3, 23, 0))).isFalse();
    }
}
