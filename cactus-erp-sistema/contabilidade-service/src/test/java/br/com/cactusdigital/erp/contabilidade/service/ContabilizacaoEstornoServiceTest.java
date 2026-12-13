package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarLancamentoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.SituacaoLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapperImpl;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ContabilizacaoEstornoServiceTest {

    private static final long EMPRESA = 1L;
    private static final EventoContabil EVENTO = EventoContabil.VENDA_FATURADA;

    private final LancamentoContabilRepository repository = mock(LancamentoContabilRepository.class);
    private final LancamentoContabilService lancamentoService = mock(LancamentoContabilService.class);
    private final ContabilizacaoEstornoService service =
            new ContabilizacaoEstornoService(repository, lancamentoService, new ContabilidadeMapperImpl());

    private static EstornarEventoRequest request() {
        return new EstornarEventoRequest(EMPRESA, EVENTO, 99L, "Venda cancelada");
    }

    @Test
    void estornaOLancamentoDaOrigem() {
        when(repository.findByEmpresaIdAndEventoContabilAndOrigemId(EMPRESA, EVENTO, 99L))
                .thenReturn(Optional.of(LancamentoContabil.builder().id(5L).empresaId(EMPRESA).build()));
        LancamentoContabilResponse estorno = mock(LancamentoContabilResponse.class);
        when(lancamentoService.estornar(any(), any())).thenReturn(estorno);

        var resultado = service.estornar(request());

        assertThat(resultado.criado()).isTrue();
        assertThat(resultado.lancamento()).isSameAs(estorno);
        verify(lancamentoService).estornar(5L, new EstornarLancamentoRequest("Venda cancelada"));
    }

    @Test
    void jaEstornadoEhIdempotenteEDevolveOEstornoExistente() {
        when(repository.findByEmpresaIdAndEventoContabilAndOrigemId(EMPRESA, EVENTO, 99L)).thenReturn(Optional.of(
                LancamentoContabil.builder().id(5L).empresaId(EMPRESA)
                        .situacao(SituacaoLancamentoContabil.ESTORNADO).estornadoPorId(6L).build()));
        when(repository.findById(6L)).thenReturn(Optional.of(LancamentoContabil.builder().id(6L).empresaId(EMPRESA).build()));

        var resultado = service.estornar(request());

        assertThat(resultado.criado()).isFalse();
        assertThat(resultado.lancamento().id()).isEqualTo(6L);
        verify(lancamentoService, never()).estornar(any(), any());
    }

    @Test
    void semLancamentoDeOrigemRecusaComCodigoDeNegocio() {
        when(repository.findByEmpresaIdAndEventoContabilAndOrigemId(any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.estornar(request()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_NAO_CONTABILIZADA);
        verify(lancamentoService, never()).estornar(any(), any());
    }

    @Test
    void origemJaEstornadaNaoPodeSerContabilizadaDeNovo() {
        LancamentoContabilRepository repo = mock(LancamentoContabilRepository.class);
        when(repo.findByEmpresaIdAndEventoContabilAndOrigemId(EMPRESA, EVENTO, 99L)).thenReturn(Optional.of(
                LancamentoContabil.builder().id(5L).empresaId(EMPRESA).situacao(SituacaoLancamentoContabil.ESTORNADO).build()));
        var contabilizacao = new ContabilizacaoService(mock(RegraContabilizacaoRepository.class), repo,
                lancamentoService, new ContabilidadeMapperImpl(), new RateioPartidasCalculator());

        assertThatThrownBy(() -> contabilizacao.contabilizar(new ContabilizarEventoRequest(
                EMPRESA, EVENTO, 99L, new BigDecimal("10.00"), LocalDate.of(2026, 12, 1), "Venda #99")))
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_JA_ESTORNADA);
        verify(lancamentoService, never()).criar(any(), any(), any(), any());
    }
}
