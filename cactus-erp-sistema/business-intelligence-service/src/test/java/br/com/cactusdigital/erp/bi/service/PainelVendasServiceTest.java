package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.entity.FaturamentoDiario;
import br.com.cactusdigital.erp.bi.entity.MetaVenda;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.MetaVendaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PainelVendasServiceTest {

    private final FaturamentoDiarioRepository faturamento = mock(FaturamentoDiarioRepository.class);
    private final MetaVendaRepository metas = mock(MetaVendaRepository.class);

    @Test
    void calculaMesProjecaoMetaEComparacao() {
        LocalDate dia = LocalDate.of(2026, 4, 10);
        when(faturamento.buscar(LocalDate.of(2026, 4, 1), dia, 1L, null))
                .thenReturn(List.of(linha(dia.minusDays(3), "700"), linha(dia, "300")));
        when(faturamento.buscar(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10), 1L, null))
                .thenReturn(List.of(linha(LocalDate.of(2026, 3, 5), "800")));
        when(metas.findByEmpresaIdAndMes(1L, LocalDate.of(2026, 4, 1)))
                .thenReturn(Optional.of(MetaVenda.builder().valor(new BigDecimal("5000")).build()));

        var painel = new PainelVendasService(faturamento, metas).painel(1L, dia);

        assertThat(painel.vendidoNoDia()).isEqualByComparingTo("300");
        assertThat(painel.vendidoNoMes()).isEqualByComparingTo("1000");
        assertThat(painel.variacaoMes().percentual()).isEqualByComparingTo("25");
        assertThat(painel.projecaoMes()).isEqualByComparingTo("3000");
        assertThat(painel.percentualAtingido()).isEqualByComparingTo("20");
        assertThat(painel.necessarioPorDia()).isEqualByComparingTo("200");
    }

    @Test
    void noUltimoDiaComparaComOMesAnteriorInteiro() {
        assertThat(PainelVendasService.mesmoTrechoAnterior(LocalDate.of(2026, 4, 30))).isEqualTo(LocalDate.of(2026, 3, 31));
    }

    private static FaturamentoDiario linha(LocalDate data, String valor) {
        return FaturamentoDiario.builder().dataReferencia(data).quantidadeVendas(1).valorLiquido(new BigDecimal(valor)).build();
    }
}
