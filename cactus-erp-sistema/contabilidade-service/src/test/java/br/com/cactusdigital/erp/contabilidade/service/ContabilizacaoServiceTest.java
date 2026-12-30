package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.OrigemLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapperImpl;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ContabilizacaoServiceTest {

    private static final long EMPRESA = 1L;

    private final RegraContabilizacaoRepository regraRepository = mock(RegraContabilizacaoRepository.class);
    private final LancamentoContabilRepository lancamentoRepository = mock(LancamentoContabilRepository.class);
    private final LancamentoContabilService lancamentoService = mock(LancamentoContabilService.class);
    private final ContabilizacaoService service = new ContabilizacaoService(
            regraRepository, lancamentoRepository, lancamentoService, new ContabilidadeMapperImpl(), new RateioPartidasCalculator());

    private static ContabilizarEventoRequest evento() {
        return new ContabilizarEventoRequest(EMPRESA, EventoContabil.VENDA_FATURADA, 99L,
                new BigDecimal("150.00"), LocalDate.of(2026, 12, 1), "NF-10");
    }

    private static RegraContabilizacao regra() {
        return RegraContabilizacao.builder()
                .empresaId(EMPRESA).evento(EventoContabil.VENDA_FATURADA)
                .contaDebito(PlanoConta.builder().id(10L).build())
                .contaCredito(PlanoConta.builder().id(20L).build())
                .historicoModelo("Venda {origemId} doc {documento}")
                .build();
    }

    @Test
    void geraLancamentoComDebitoECreditoDeMesmoValorEOrigem() {
        when(lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(EMPRESA, EventoContabil.VENDA_FATURADA, 99L))
                .thenReturn(Optional.empty());
        when(regraRepository.findByEmpresaIdAndEventoAndSituacao(EMPRESA, EventoContabil.VENDA_FATURADA, Situacao.ATIVO))
                .thenReturn(Optional.of(regra()));
        LancamentoContabilResponse gerado = mock(LancamentoContabilResponse.class);
        when(lancamentoService.criar(any(), any(), any(), any(), any())).thenReturn(gerado);

        var resultado = service.contabilizar(evento());

        assertThat(resultado.criado()).isTrue();
        assertThat(resultado.lancamento()).isSameAs(gerado);
        var captor = ArgumentCaptor.forClass(LancamentoContabilRequest.class);
        verify(lancamentoService).criar(captor.capture(), org.mockito.ArgumentMatchers.eq(OrigemLancamentoContabil.VENDA),
                org.mockito.ArgumentMatchers.eq(99L), org.mockito.ArgumentMatchers.eq(EventoContabil.VENDA_FATURADA),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("150.00")));
        var req = captor.getValue();
        assertThat(req.historico()).isEqualTo("Venda 99 doc NF-10");
        assertThat(req.partidas()).hasSize(2);
        assertThat(req.partidas().get(0).tipoPartida()).isEqualTo(TipoPartida.DEBITO);
        assertThat(req.partidas().get(0).contaId()).isEqualTo(10L);
        assertThat(req.partidas().get(1).tipoPartida()).isEqualTo(TipoPartida.CREDITO);
        assertThat(req.partidas().get(1).contaId()).isEqualTo(20L);
        assertThat(req.partidas()).allSatisfy(p -> assertThat(p.valor()).isEqualByComparingTo("150.00"));
    }

    @Test
    void reenvioDaMesmaOrigemDevolveOExistenteSemCriarOutro() {
        when(lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(EMPRESA, EventoContabil.VENDA_FATURADA, 99L))
                .thenReturn(Optional.of(LancamentoContabil.builder().id(5L).empresaId(EMPRESA).build()));

        var resultado = service.contabilizar(evento());

        assertThat(resultado.criado()).isFalse();
        assertThat(resultado.lancamento().id()).isEqualTo(5L);
        verify(lancamentoService, never()).criar(any(), any(), any(), any(), any());
        verify(regraRepository, never()).findByEmpresaIdAndEventoAndSituacao(any(), any(), any());
    }

    @Test
    void semRegraAtivaRecusaComCodigoProprio() {
        when(lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(any(), any(), any())).thenReturn(Optional.empty());
        when(regraRepository.findByEmpresaIdAndEventoAndSituacao(any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.contabilizar(evento()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_NAO_ENCONTRADA);
        verify(lancamentoService, never()).criar(any(), any(), any(), any(), any());
    }

    @Test
    void historicoEhTruncadoEm250() {
        String modelo = "x".repeat(300);
        assertThat(ContabilizacaoService.montarHistorico(modelo, evento())).hasSize(250);
    }
}
