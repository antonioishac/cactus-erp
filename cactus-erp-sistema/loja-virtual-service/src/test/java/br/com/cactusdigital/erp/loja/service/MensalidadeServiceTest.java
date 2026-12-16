package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.MensalidadeLoja;
import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.MensalidadeLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class MensalidadeServiceTest {

    private final MensalidadeLojaRepository repository = mock(MensalidadeLojaRepository.class);
    private final LojaRepository lojaRepository = mock(LojaRepository.class);
    private final EscopoLoja escopo = mock(EscopoLoja.class);
    private MensalidadeService service;

    @BeforeEach
    void preparar() {
        service = new MensalidadeService(repository, lojaRepository, escopo, mock(MensalidadeAvisoService.class));
        ReflectionTestUtils.setField(service, "valorBasico", new BigDecimal("99.00"));
        ReflectionTestUtils.setField(service, "valorIntermediario", new BigDecimal("199.00"));
        ReflectionTestUtils.setField(service, "valorPremium", new BigDecimal("399.00"));
        ReflectionTestUtils.setField(service, "diaVencimento", 31);
        ReflectionTestUtils.setField(service, "inadimplenciaDias", 15);
    }

    private Loja loja(long id, PlanoAssinatura plano, SituacaoAssinatura situacao, LocalDate inicio) {
        Loja l = Loja.builder().nome("L" + id).subdominio("l" + id).planoAssinatura(plano)
                .situacaoAssinatura(situacao).dataInicioAssinatura(inicio).build();
        l.setId(id);
        return l;
    }

    @Test
    void geraPorPlanoPulaCanceladaIniciadaDepoisEJaExistente() {
        YearMonth fev = YearMonth.now();
        when(lojaRepository.findAll()).thenReturn(List.of(
                loja(1, PlanoAssinatura.BASICO, SituacaoAssinatura.ATIVA, null),
                loja(2, PlanoAssinatura.PREMIUM, SituacaoAssinatura.CANCELADA, null),
                loja(3, PlanoAssinatura.PREMIUM, SituacaoAssinatura.ATIVA, fev.plusMonths(1).atDay(1)),
                loja(4, PlanoAssinatura.INTERMEDIARIO, SituacaoAssinatura.ATIVA, fev.atEndOfMonth()),
                loja(5, PlanoAssinatura.BASICO, SituacaoAssinatura.ATIVA, null)));
        when(repository.existsByLojaIdAndCompetencia(5L, fev.toString())).thenReturn(true);

        var resposta = service.gerar(fev);

        assertThat(resposta.geradas()).isEqualTo(2);
        ArgumentCaptor<MensalidadeLoja> salvas = ArgumentCaptor.forClass(MensalidadeLoja.class);
        verify(repository, org.mockito.Mockito.times(2)).save(salvas.capture());
        assertThat(salvas.getAllValues()).extracting(MensalidadeLoja::getLojaId).containsExactly(1L, 4L);
        assertThat(salvas.getAllValues()).extracting(MensalidadeLoja::getValor)
                .containsExactly(new BigDecimal("99.00"), new BigDecimal("199.00"));
        // dia 31 em fevereiro vira o último dia do mês
        assertThat(salvas.getValue().getVencimento()).isEqualTo(fev.atEndOfMonth());
    }

    @Test
    void baixarReativaLojaSuspensaQuandoNaoRestaAtraso() {
        MensalidadeLoja m = MensalidadeLoja.builder().lojaId(7L).competencia("2027-01").plano(PlanoAssinatura.BASICO)
                .valor(new BigDecimal("99.00")).vencimento(LocalDate.now().minusDays(40)).build();
        m.setId(10L);
        Loja suspensa = loja(7, PlanoAssinatura.BASICO, SituacaoAssinatura.INADIMPLENTE, null);
        when(repository.findById(10L)).thenReturn(Optional.of(m));
        when(lojaRepository.findById(7L)).thenReturn(Optional.of(suspensa));
        when(repository.existsByLojaIdAndSituacaoCobrancaAndVencimentoBefore(anyLong(), any(), any())).thenReturn(false);

        var resposta = service.baixar(10L, LocalDate.now().minusDays(1));

        assertThat(resposta.situacaoCobranca()).isEqualTo(SituacaoMensalidade.PAGA);
        assertThat(resposta.dataPagamento()).isEqualTo(LocalDate.now().minusDays(1));
        assertThat(suspensa.getSituacaoAssinatura()).isEqualTo(SituacaoAssinatura.ATIVA);
    }

    @Test
    void baixarMensalidadeJaPagaEhRecusado() {
        MensalidadeLoja m = MensalidadeLoja.builder().lojaId(7L).competencia("2027-01").plano(PlanoAssinatura.BASICO)
                .valor(BigDecimal.TEN).vencimento(LocalDate.of(2027, 1, 10)).situacaoCobranca(SituacaoMensalidade.PAGA).build();
        when(repository.findById(10L)).thenReturn(Optional.of(m));

        assertThatThrownBy(() -> service.baixar(10L, null)).isInstanceOf(BusinessException.class);
    }

    @Test
    void suspendeSoQuemEstaAtivaEJaPassouDaCarencia() {
        LocalDate hoje = LocalDate.of(2027, 2, 28);
        Loja ativa = loja(1, PlanoAssinatura.BASICO, SituacaoAssinatura.ATIVA, null);
        Loja cancelada = loja(2, PlanoAssinatura.BASICO, SituacaoAssinatura.CANCELADA, null);
        when(repository.lojasComAtrasoAntesDe(hoje.minusDays(15))).thenReturn(List.of(1L, 2L));
        when(lojaRepository.findById(1L)).thenReturn(Optional.of(ativa));
        when(lojaRepository.findById(2L)).thenReturn(Optional.of(cancelada));

        assertThat(service.suspenderInadimplentes(hoje)).isEqualTo(1);
        assertThat(ativa.getSituacaoAssinatura()).isEqualTo(SituacaoAssinatura.INADIMPLENTE);
        assertThat(cancelada.getSituacaoAssinatura()).isEqualTo(SituacaoAssinatura.CANCELADA);
    }

    @Test
    void carenciaZeroNuncaSuspende() {
        ReflectionTestUtils.setField(service, "inadimplenciaDias", 0);

        assertThat(service.suspenderInadimplentes(LocalDate.of(2027, 2, 28))).isZero();
        verify(repository, never()).lojasComAtrasoAntesDe(any());
    }

    @Test
    void competenciaForaDoMesAtualOuProximoEhRecusada() {
        assertThatThrownBy(() -> service.gerar(YearMonth.now().minusMonths(1))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.gerar(YearMonth.now().plusMonths(2))).isInstanceOf(BusinessException.class);
    }

    @Test
    void dataDePagamentoFuturaEhRecusada() {
        MensalidadeLoja m = MensalidadeLoja.builder().lojaId(7L).competencia("2027-01").plano(PlanoAssinatura.BASICO)
                .valor(BigDecimal.TEN).vencimento(LocalDate.now()).build();
        when(repository.findById(10L)).thenReturn(Optional.of(m));

        assertThatThrownBy(() -> service.baixar(10L, LocalDate.now().plusDays(1))).isInstanceOf(BusinessException.class);
    }

    @Test
    void baixarMensalidadeEmDiaNaoReativaSuspensaoManual() {
        MensalidadeLoja m = MensalidadeLoja.builder().lojaId(7L).competencia("2027-01").plano(PlanoAssinatura.BASICO)
                .valor(BigDecimal.TEN).vencimento(LocalDate.now().plusDays(5)).build();
        Loja suspensa = loja(7, PlanoAssinatura.BASICO, SituacaoAssinatura.INADIMPLENTE, null);
        when(repository.findById(10L)).thenReturn(Optional.of(m));
        when(lojaRepository.findById(7L)).thenReturn(Optional.of(suspensa));

        service.baixar(10L, null);

        assertThat(suspensa.getSituacaoAssinatura()).isEqualTo(SituacaoAssinatura.INADIMPLENTE);
    }
}
