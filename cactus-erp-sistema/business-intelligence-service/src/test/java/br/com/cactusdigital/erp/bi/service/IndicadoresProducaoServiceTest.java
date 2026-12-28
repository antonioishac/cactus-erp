package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.web.client.RestClient;
import org.junit.jupiter.api.Test;

class IndicadoresProducaoServiceTest {

    @Test
    void custoOcultoPeloProdutorViraZeroNaSoma() {
        var soma = IndicadoresProducaoService.somar(List.of(
                new IndicadoresProducaoService.Linha(7L, BigDecimal.TEN, BigDecimal.ONE, null, null, null))).get(7L);

        assertThat(soma.boa()).isEqualByComparingTo("10");
        assertThat(soma.refugo()).isEqualByComparingTo("1");
        assertThat(soma.real()).isEqualByComparingTo("0");
    }

    @Test
    void producaoForaDoArViraAvisoEmVezDeErro() {
        var vendas = mock(MaisVendidosService.class);
        var agora = ZonedDateTime.now();
        var janela = new MaisVendidosService.Janela(agora.minusDays(1), agora);
        var resultado = mock(MaisVendidosService.Resultado.class);
        when(resultado.atual()).thenReturn(janela);
        when(resultado.itens()).thenReturn(List.of());
        when(vendas.ranking(any(), any(), any(), any(), anyBoolean())).thenReturn(resultado);
        when(vendas.janelaDe(any())).thenReturn(agora.toInstant());
        var service = new IndicadoresProducaoService(RestClient.create("http://localhost:1"), vendas, null);

        var resposta = service.consultar(1L, PeriodoMaisVendidos.MES, true, "Bearer x");

        assertThat(resposta.aviso()).isNotNull();
        assertThat(resposta.produtos()).isEmpty();
        assertThat(resposta.quantidadeBoa()).isNull();
    }
}
