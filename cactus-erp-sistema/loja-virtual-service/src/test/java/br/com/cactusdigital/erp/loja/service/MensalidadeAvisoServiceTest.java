package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.MensalidadeLoja;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.MensalidadeLojaRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MensalidadeAvisoServiceTest {

    private final NotificacaoLojaRepository notificacoes = mock(NotificacaoLojaRepository.class);
    private final MensalidadeLojaRepository mensalidades = mock(MensalidadeLojaRepository.class);
    private final LojaRepository lojas = mock(LojaRepository.class);
    private final MensalidadeAvisoService service = new MensalidadeAvisoService(notificacoes, mensalidades, lojas);

    private Loja loja(String email) {
        Loja l = Loja.builder().nome("Boutique").subdominio("b").emailContato(email).build();
        l.setId(1L);
        return l;
    }

    private MensalidadeLoja mensalidade() {
        MensalidadeLoja m = MensalidadeLoja.builder().lojaId(1L).competencia("2027-02").plano(PlanoAssinatura.BASICO)
                .valor(new BigDecimal("99.00")).vencimento(LocalDate.of(2027, 2, 10)).build();
        m.setId(5L);
        return m;
    }

    @Test
    void avisaNoEmailDeContatoUmaVezPorEvento() {
        service.registrar(mensalidade(), loja("dono@loja.com"), EventoNotificacao.MENSALIDADE_GERADA);

        ArgumentCaptor<NotificacaoLoja> n = ArgumentCaptor.forClass(NotificacaoLoja.class);
        verify(notificacoes).save(n.capture());
        assertThat(n.getValue().getDestinatario()).isEqualTo("dono@loja.com");
        assertThat(n.getValue().getMensalidadeId()).isEqualTo(5L);
        assertThat(n.getValue().getAssunto()).contains("02/2027");
        assertThat(n.getValue().getCorpo()).contains("10/02/2027");
    }

    @Test
    void semEmailOuJaAvisadoNaoCria() {
        service.registrar(mensalidade(), loja(" "), EventoNotificacao.MENSALIDADE_GERADA);
        when(notificacoes.existsByMensalidadeIdAndEvento(5L, EventoNotificacao.MENSALIDADE_GERADA)).thenReturn(true);
        service.registrar(mensalidade(), loja("dono@loja.com"), EventoNotificacao.MENSALIDADE_GERADA);

        verify(notificacoes, never()).save(any());
    }

    @Test
    void avisaVencidasAbertasSoUmaVez() {
        LocalDate hoje = LocalDate.of(2027, 2, 20);
        MensalidadeLoja nova = mensalidade();
        MensalidadeLoja jaAvisada = mensalidade();
        jaAvisada.setId(6L);
        when(mensalidades.findBySituacaoCobrancaAndVencimentoBefore(SituacaoMensalidade.ABERTA, hoje))
                .thenReturn(List.of(nova, jaAvisada));
        when(notificacoes.existsByMensalidadeIdAndEvento(6L, EventoNotificacao.MENSALIDADE_VENCIDA)).thenReturn(true);
        when(lojas.findById(1L)).thenReturn(Optional.of(loja("dono@loja.com")));

        assertThat(service.avisarVencidas(hoje)).isEqualTo(1);
        verify(notificacoes).save(any(NotificacaoLoja.class));
    }
}
