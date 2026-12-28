package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.dto.AgregadoDimensao;
import br.com.cactusdigital.erp.bi.dto.CanalVenda;
import br.com.cactusdigital.erp.bi.dto.FaturamentoComparativoResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoDimensaoItemResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoDimensaoResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoIndicadorResponse;
import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FaturamentoDimensaoServiceTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 3, 1);
    private static final LocalDate FIM = LocalDate.of(2026, 3, 31);
    private static final LocalDate ANT_INICIO = LocalDate.of(2026, 1, 29);
    private static final LocalDate ANT_FIM = LocalDate.of(2026, 2, 28);

    private final FaturamentoDimensaoDiarioRepository repository = mock(FaturamentoDimensaoDiarioRepository.class);
    private final IndicadoresService indicadores = mock(IndicadoresService.class);
    private final FaturamentoDimensaoService service = new FaturamentoDimensaoService(repository, indicadores);

    private static AgregadoDimensao agregado(String chave, String nome, long vendas, String itens, String valor) {
        return new AgregadoDimensao(chave, nome, vendas, new BigDecimal(itens), new BigDecimal(valor));
    }

    @Test
    void rankingSemCompararNaoConsultaPeriodoAnterior() {
        Pageable pageable = PageRequest.of(0, 10);
        when(repository.ranking(eq(DimensaoFaturamento.VENDEDOR), eq(INICIO), eq(FIM), eq(1L), eq("B2B"), any()))
                .thenReturn(new PageImpl<>(List.of(agregado("7", "Ana", 4, "0", "300"), agregado("8", "Bia", 1, "0", "100")), pageable, 2));
        when(repository.total(DimensaoFaturamento.VENDEDOR, INICIO, FIM, 1L, "B2B")).thenReturn(new BigDecimal("400"));

        FaturamentoDimensaoResponse resposta = service.ranking(DimensaoFaturamento.VENDEDOR, INICIO, FIM, 1L, CanalVenda.B2B, false, false, pageable);

        assertThat(resposta.periodoAnterior()).isNull();
        assertThat(resposta.variacaoTotal()).isNull();
        FaturamentoDimensaoItemResponse primeiro = resposta.itens().conteudo().get(0);
        assertThat(primeiro.nome()).isEqualTo("Ana");
        assertThat(primeiro.participacaoPercentual()).isEqualByComparingTo("75.00");
        assertThat(primeiro.ticketMedio()).isEqualByComparingTo("75.00");
        assertThat(primeiro.valorAnterior()).isNull();
        assertThat(primeiro.variacao()).isNull();
        verify(repository, never()).porChaves(any(), any(), any(), any(), any(), anyCollection());
    }

    @Test
    void rankingComCompararTrazVariacaoPorLinhaETotal() {
        Pageable pageable = PageRequest.of(0, 10);
        when(repository.ranking(eq(DimensaoFaturamento.PRODUTO), eq(INICIO), eq(FIM), eq(null), eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(agregado("1", "Arroz", 5, "12", "300"), agregado("2", "Feijão", 2, "3", "100")), pageable, 2));
        when(repository.total(DimensaoFaturamento.PRODUTO, INICIO, FIM, null, null)).thenReturn(new BigDecimal("400"));
        when(repository.total(DimensaoFaturamento.PRODUTO, ANT_INICIO, ANT_FIM, null, null)).thenReturn(new BigDecimal("500"));
        when(repository.porChaves(eq(DimensaoFaturamento.PRODUTO), eq(ANT_INICIO), eq(ANT_FIM), eq(null), eq(null), anyCollection()))
                .thenReturn(List.of(agregado("1", "Arroz", 4, "10", "200")));

        FaturamentoDimensaoResponse resposta = service.ranking(DimensaoFaturamento.PRODUTO, INICIO, FIM, null, null, true, false, pageable);

        assertThat(resposta.periodoAnterior().inicio()).isEqualTo(ANT_INICIO);
        assertThat(resposta.periodoAnterior().fim()).isEqualTo(ANT_FIM);
        assertThat(resposta.variacaoTotal().absoluta()).isEqualByComparingTo("-100");
        assertThat(resposta.variacaoTotal().percentual()).isEqualByComparingTo("-20.00");
        FaturamentoDimensaoItemResponse arroz = resposta.itens().conteudo().get(0);
        assertThat(arroz.valorAnterior()).isEqualByComparingTo("200");
        assertThat(arroz.variacao().percentual()).isEqualByComparingTo("50.00");
        FaturamentoDimensaoItemResponse feijao = resposta.itens().conteudo().get(1);
        assertThat(feijao.valorAnterior()).isEqualByComparingTo("0");
        assertThat(feijao.variacao().absoluta()).isEqualByComparingTo("100");
        assertThat(feijao.variacao().percentual()).isNull();
    }

    @Test
    void rankingIgnoraOrdenacaoDoClienteMantendoApenasPaginacao() {
        Pageable pageable = PageRequest.of(2, 5, org.springframework.data.domain.Sort.by("valor"));
        when(repository.ranking(any(), any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(), pageable, 0));
        when(repository.total(any(), any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);

        FaturamentoDimensaoResponse resposta = service.ranking(DimensaoFaturamento.FORMA_PAGAMENTO, INICIO, FIM, null, null, false, false, pageable);

        verify(repository).ranking(DimensaoFaturamento.FORMA_PAGAMENTO, INICIO, FIM, null, null, PageRequest.of(2, 5));
        assertThat(resposta.valorTotal()).isEqualByComparingTo("0");
        assertThat(resposta.itens().conteudo()).isEmpty();
    }

    @Test
    void rankingComPeriodoInvertidoLancaErroDeNegocio() {
        assertThatThrownBy(() -> service.ranking(DimensaoFaturamento.VENDEDOR, FIM, INICIO, null, null, false, false, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void comparativoCalculaVariacaoEntrePeriodos() {
        when(indicadores.faturamento(INICIO, FIM, 1L, null)).thenReturn(resultado(10, "1100", "100", "1000"));
        when(indicadores.faturamento(ANT_INICIO, ANT_FIM, 1L, null)).thenReturn(resultado(8, "850", "50", "800"));

        FaturamentoComparativoResponse resposta = service.comparativo(INICIO, FIM, 1L, null);

        assertThat(resposta.periodoAnterior().inicio()).isEqualTo(ANT_INICIO);
        assertThat(resposta.quantidadeVendas().absoluta()).isEqualByComparingTo("2");
        assertThat(resposta.quantidadeVendas().percentual()).isEqualByComparingTo("25.00");
        assertThat(resposta.valorLiquido().absoluta()).isEqualByComparingTo("200");
        assertThat(resposta.valorLiquido().percentual()).isEqualByComparingTo("25.00");
        assertThat(resposta.ticketMedio().absoluta()).isEqualByComparingTo("0");
    }

    private static FaturamentoIndicadorResponse resultado(int vendas, String bruto, String devolvido, String liquido) {
        BigDecimal liq = new BigDecimal(liquido);
        return new FaturamentoIndicadorResponse(vendas, new BigDecimal(bruto), new BigDecimal(devolvido), liq,
                liq.divide(BigDecimal.valueOf(vendas), 2, java.math.RoundingMode.HALF_UP), List.of());
    }
}
