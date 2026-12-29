package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarLancamentoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.RegraPartidaRequest;
import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.CentroCusto;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PartidaContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacaoPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapperImpl;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Motor com regras de várias partidas/rateio: contabilização, validação na criação e estorno. */
class ContabilizacaoMultiPartidaTest {

    private static final long EMPRESA = 1L;

    private final RegraContabilizacaoRepository regraRepository = mock(RegraContabilizacaoRepository.class);
    private final LancamentoContabilRepository lancamentoRepository = mock(LancamentoContabilRepository.class);
    private final LancamentoContabilService lancamentoService = mock(LancamentoContabilService.class);
    private final ContabilizacaoService contabilizacao = new ContabilizacaoService(
            regraRepository, lancamentoRepository, lancamentoService, new ContabilidadeMapperImpl(), new RateioPartidasCalculator());

    private final PlanoContaService planoContaService = mock(PlanoContaService.class);
    private final CentroCustoService centroCustoService = mock(CentroCustoService.class);
    private final RegraContabilizacaoService regraService = new RegraContabilizacaoService(
            regraRepository, planoContaService, centroCustoService, new ContabilidadeMapperImpl(), new RateioPartidasCalculator());

    private static PlanoConta conta(long id) {
        return PlanoConta.builder().id(id).empresaId(EMPRESA).codigo("1." + id).nome("Conta " + id).contaAnalitica(true).build();
    }

    private static RegraContabilizacaoPartida partida(RegraContabilizacao regra, int ordem, TipoPartida tipo, long conta,
                                                      Long centro, BaseValorPartida base, String pct) {
        return RegraContabilizacaoPartida.builder().regra(regra).ordem(ordem).tipoPartida(tipo)
                .conta(conta(conta)).centroCusto(centro == null ? null : CentroCusto.builder().id(centro).empresaId(EMPRESA).build())
                .baseValor(base).percentual(new BigDecimal(pct)).build();
    }

    private static RegraPartidaRequest req(TipoPartida tipo, long conta, Long centro, BaseValorPartida base, String pct) {
        return new RegraPartidaRequest(tipo, conta, centro, base, new BigDecimal(pct));
    }

    private static RegraContabilizacaoRequest regraRequest(Long debito, Long credito, List<RegraPartidaRequest> partidas) {
        return new RegraContabilizacaoRequest(EMPRESA, EventoContabil.CONTA_RECEBER_BAIXADA, null, debito, credito, null,
                "Baixa {origemId}", null, partidas);
    }

    @Test
    void contabilizaRegraComRateioPorCentroDeCustoEValorComposto() {
        RegraContabilizacao regra = RegraContabilizacao.builder().empresaId(EMPRESA).evento(EventoContabil.CONTA_RECEBER_BAIXADA)
                .historicoModelo("Baixa {origemId}").build();
        regra.getPartidas().addAll(List.of(
                partida(regra, 0, TipoPartida.DEBITO, 1, null, BaseValorPartida.TOTAL, "100"),
                partida(regra, 1, TipoPartida.CREDITO, 3, 10L, BaseValorPartida.PRINCIPAL, "50"),
                partida(regra, 2, TipoPartida.CREDITO, 3, 11L, BaseValorPartida.PRINCIPAL, "50"),
                partida(regra, 3, TipoPartida.CREDITO, 4, null, BaseValorPartida.JUROS, "100")));
        when(lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(any(), any(), any())).thenReturn(Optional.empty());
        when(regraRepository.findByEmpresaIdAndEventoAndSituacao(EMPRESA, EventoContabil.CONTA_RECEBER_BAIXADA, Situacao.ATIVO))
                .thenReturn(Optional.of(regra));
        when(lancamentoService.criar(any(), any(), any(), any(), any())).thenReturn(mock(LancamentoContabilResponse.class));

        // principal 100.01 (rateio 50/50 -> 50.01 + 50.00), juros 9.99, total 110.00
        contabilizacao.contabilizar(new ContabilizarEventoRequest(EMPRESA, EventoContabil.CONTA_RECEBER_BAIXADA, 5L,
                new BigDecimal("110.00"), LocalDate.of(2026, 12, 1), "T-9",
                new BigDecimal("100.01"), new BigDecimal("9.99"), null, null));

        var captor = ArgumentCaptor.forClass(LancamentoContabilRequest.class);
        verify(lancamentoService).criar(captor.capture(), any(), eq(5L), any(), any());
        var partidas = captor.getValue().partidas();
        assertThat(partidas).hasSize(4);
        var creditos = partidas.stream().filter(p -> p.tipoPartida() == TipoPartida.CREDITO).toList();
        assertThat(creditos.get(0).valor()).isEqualByComparingTo("50.01"); // 100.01 * 50% = 50.005 -> 50.01 (HALF_UP)
        assertThat(creditos.get(1).valor()).isEqualByComparingTo("50.00"); // última leva a diferença de centavos
        assertThat(creditos.get(0).centroCustoId()).isEqualTo(10L);
        assertThat(creditos.get(1).centroCustoId()).isEqualTo(11L);
        assertThat(creditos.stream().map(p -> p.valor()).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("110.00");
    }

    @Test
    void regraSemPartidasFilhasContinuaUsandoOParAntigo() {
        RegraContabilizacao regra = RegraContabilizacao.builder().empresaId(EMPRESA).evento(EventoContabil.VENDA_FATURADA)
                .contaDebito(conta(10)).contaCredito(conta(20)).historicoModelo("Venda").build();
        when(lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(any(), any(), any())).thenReturn(Optional.empty());
        when(regraRepository.findByEmpresaIdAndEventoAndSituacao(any(), any(), any())).thenReturn(Optional.of(regra));
        when(lancamentoService.criar(any(), any(), any(), any(), any())).thenReturn(mock(LancamentoContabilResponse.class));

        contabilizacao.contabilizar(new ContabilizarEventoRequest(EMPRESA, EventoContabil.VENDA_FATURADA, 1L,
                new BigDecimal("80.00"), LocalDate.of(2026, 12, 1), null));

        var captor = ArgumentCaptor.forClass(LancamentoContabilRequest.class);
        verify(lancamentoService).criar(captor.capture(), any(), any(), any(), any());
        assertThat(captor.getValue().partidas()).extracting(p -> p.contaId()).containsExactly(10L, 20L);
    }

    @Test
    void criaRegraComPartidasValidasELimpaOParAntigo() {
        when(planoContaService.buscarEntidade(1L)).thenReturn(conta(1));
        when(planoContaService.buscarEntidade(3L)).thenReturn(conta(3));
        when(centroCustoService.buscarEntidade(10L)).thenReturn(CentroCusto.builder().id(10L).empresaId(EMPRESA).build());
        when(centroCustoService.buscarEntidade(11L)).thenReturn(CentroCusto.builder().id(11L).empresaId(EMPRESA).build());
        when(regraRepository.save(any(RegraContabilizacao.class))).thenAnswer(i -> i.getArgument(0));

        var resposta = regraService.criar(regraRequest(null, null, List.of(
                req(TipoPartida.DEBITO, 1, null, null, "100"),
                req(TipoPartida.CREDITO, 3, 10L, null, "60"),
                req(TipoPartida.CREDITO, 3, 11L, null, "40"))));

        assertThat(resposta.partidas()).hasSize(3);
        assertThat(resposta.contaDebitoId()).isNull();
        assertThat(resposta.partidas().get(1).centroCustoId()).isEqualTo(10L);
        assertThat(resposta.partidas().get(0).baseValor()).isEqualTo(BaseValorPartida.TOTAL);
    }

    @Test
    void recusaMisturarParAntigoComPartidas() {
        assertThatThrownBy(() -> regraService.criar(regraRequest(1L, 3L, List.of(req(TipoPartida.DEBITO, 1, null, null, "100")))))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_MODO_AMBIGUO);
    }

    @Test
    void recusaRegraSemContaNemPartidas() {
        assertThatThrownBy(() -> regraService.criar(regraRequest(null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_SEM_CONTAS);
    }

    @Test
    void recusaRateioQueNaoSoma100() {
        when(planoContaService.buscarEntidade(1L)).thenReturn(conta(1));
        when(planoContaService.buscarEntidade(3L)).thenReturn(conta(3));

        assertThatThrownBy(() -> regraService.criar(regraRequest(null, null, List.of(
                req(TipoPartida.DEBITO, 1, null, null, "100"),
                req(TipoPartida.CREDITO, 3, null, null, "70"),
                req(TipoPartida.CREDITO, 3, null, null, "20")))))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_RATEIO_PERCENTUAL_INVALIDO);
        verify(regraRepository, never()).save(any());
    }

    @Test
    void recusaContaSinteticaNaPartida() {
        when(planoContaService.buscarEntidade(1L)).thenReturn(
                PlanoConta.builder().id(1L).empresaId(EMPRESA).contaAnalitica(false).build());

        assertThatThrownBy(() -> regraService.criar(regraRequest(null, null, List.of(
                req(TipoPartida.DEBITO, 1, null, null, "100"), req(TipoPartida.CREDITO, 3, null, null, "100")))))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.PLANO_CONTA_NAO_ANALITICA_PARA_LANCAMENTO);
    }

    @Test
    void estornoInverteTodasAsPartidasDeUmLancamentoMultiPartida() {
        var repo = mock(LancamentoContabilRepository.class);
        var service = new LancamentoContabilService(repo, planoContaService, centroCustoService, new ContabilidadeMapperImpl());
        LancamentoContabil original = LancamentoContabil.builder().id(5L).empresaId(EMPRESA).historico("Baixa").build();
        original.getPartidas().addAll(List.of(
                PartidaContabil.builder().conta(conta(1)).tipoPartida(TipoPartida.DEBITO).valor(new BigDecimal("110.00")).build(),
                PartidaContabil.builder().conta(conta(3)).centroCusto(CentroCusto.builder().id(10L).build())
                        .tipoPartida(TipoPartida.CREDITO).valor(new BigDecimal("50.01")).build(),
                PartidaContabil.builder().conta(conta(3)).centroCusto(CentroCusto.builder().id(11L).build())
                        .tipoPartida(TipoPartida.CREDITO).valor(new BigDecimal("50.00")).build(),
                PartidaContabil.builder().conta(conta(4)).tipoPartida(TipoPartida.CREDITO).valor(new BigDecimal("9.99")).build()));
        when(repo.findById(5L)).thenReturn(Optional.of(original));
        when(repo.marcarEstornado(5L)).thenReturn(1);
        when(repo.save(any(LancamentoContabil.class))).thenAnswer(i -> i.getArgument(0));

        service.estornar(5L, new EstornarLancamentoRequest("cancelado"));

        var captor = ArgumentCaptor.forClass(LancamentoContabil.class);
        verify(repo).save(captor.capture());
        var estorno = captor.getValue();
        assertThat(estorno.getPartidas()).hasSize(4);
        assertThat(estorno.getPartidas().get(0).getTipoPartida()).isEqualTo(TipoPartida.CREDITO);
        assertThat(estorno.getPartidas().subList(1, 4)).allSatisfy(p -> assertThat(p.getTipoPartida()).isEqualTo(TipoPartida.DEBITO));
        assertThat(estorno.getPartidas().get(1).getCentroCusto().getId()).isEqualTo(10L);
        assertThat(estorno.getPartidas().stream().map(PartidaContabil::getValor).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("220.00");
    }
}
