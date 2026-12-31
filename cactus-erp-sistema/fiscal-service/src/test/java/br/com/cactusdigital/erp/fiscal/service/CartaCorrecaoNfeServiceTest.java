package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoRequest;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CartaCorrecaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoCartaCorrecao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.CartaCorrecaoNfeRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.EventosNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** {@link CartaCorrecaoNfeService}: só nota autorizada, sequência avança só com carta homologada, limite de 20. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CartaCorrecaoNfeServiceTest {

    private static final CartaCorrecaoRequest PEDIDO = new CartaCorrecaoRequest("  Corrigir o complemento do endereco do destinatario  ");

    @Mock private NotaFiscalEletronicaRepository notaRepository;
    @Mock private CartaCorrecaoNfeRepository repository;
    @Mock private CadastroClient cadastroClient;
    @Mock private EventosNfe eventosNfe;
    @Mock private br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao travaHomologacao;
    @Mock private FiscalMapper mapper;
    @org.mockito.Spy private Transmissoes transmissoes = new Transmissoes(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    @InjectMocks private CartaCorrecaoNfeService service;

    private NotaFiscalEletronica nota;

    @BeforeEach
    void notaAutorizada() {
        nota = NotaFiscalEletronica.builder().empresaId(1L).serie("1").numero(10L).ambiente(AmbienteFiscal.HOMOLOGACAO)
                .chaveAcesso("35261011222333000181550010000000101234567890").protocoloAutorizacao("135260000000010")
                .situacao(SituacaoNotaFiscal.AUTORIZADA).build();
        nota.setId(7L);
        when(notaRepository.findById(7L)).thenReturn(Optional.of(nota));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void notaNaoAutorizadaNaoRecebeCarta() {
        nota.setSituacao(SituacaoNotaFiscal.CANCELADA);

        assertThatThrownBy(() -> service.corrigir(7L, PEDIDO)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(eventosNfe);
    }

    @Test
    void homologadaUsaSequenciaSeguinteEGuardaOEvento() {
        when(repository.countByNotaFiscalIdAndSituacao(7L, SituacaoCartaCorrecao.HOMOLOGADA)).thenReturn(2L);
        Instant registro = Instant.parse("2026-12-15T13:00:00Z");
        when(eventosNfe.corrigir(any(), any(), any(), anyString(), anyInt()))
                .thenReturn(new RetornoEventoSefaz(true, "135", "Evento registrado e vinculado a NF-e", "135260000000123", registro, "<retEnvEvento/>"));

        service.corrigir(7L, PEDIDO);

        verify(eventosNfe).corrigir(any(), any(), any(), eq("Corrigir o complemento do endereco do destinatario"), eq(3));
        ArgumentCaptor<CartaCorrecaoNfe> salvo = ArgumentCaptor.forClass(CartaCorrecaoNfe.class);
        verify(repository).save(salvo.capture());
        assertThat(salvo.getValue().getSituacao()).isEqualTo(SituacaoCartaCorrecao.HOMOLOGADA);
        assertThat(salvo.getValue().getSequencia()).isEqualTo((short) 3);
        assertThat(salvo.getValue().getProtocolo()).isEqualTo("135260000000123");
        assertThat(salvo.getValue().getDataRegistro()).isEqualTo(registro);
        assertThat(salvo.getValue().getXmlEvento()).isEqualTo("<retEnvEvento/>");
        assertThat(nota.getSituacao()).isEqualTo(SituacaoNotaFiscal.AUTORIZADA);
    }

    @Test
    void rejeicaoFicaRegistradaESemDataDeRegistro() {
        when(eventosNfe.corrigir(any(), any(), any(), anyString(), anyInt()))
                .thenReturn(new RetornoEventoSefaz(false, "494", "Chave de Acesso inexistente", null, null, null));

        service.corrigir(7L, PEDIDO);

        ArgumentCaptor<CartaCorrecaoNfe> salvo = ArgumentCaptor.forClass(CartaCorrecaoNfe.class);
        verify(repository).save(salvo.capture());
        assertThat(salvo.getValue().getSituacao()).isEqualTo(SituacaoCartaCorrecao.REJEITADA);
        assertThat(salvo.getValue().getSequencia()).isEqualTo((short) 1);
        assertThat(salvo.getValue().getDataRegistro()).isNull();
        assertThat(salvo.getValue().getMensagemSefaz()).contains("494");
    }

    @Test
    void falhaDeComunicacaoVira502SemGravarNada() {
        when(eventosNfe.corrigir(any(), any(), any(), anyString(), anyInt())).thenThrow(new FalhaComunicacaoSefazException(null, new IOException("timeout")));

        assertThatThrownBy(() -> service.corrigir(7L, PEDIDO))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ));
        verify(repository, never()).save(any());
    }

    @Test
    void vigesimaPrimeiraCartaERecusadaAntesDeIrASefaz() {
        when(repository.countByNotaFiscalIdAndSituacao(7L, SituacaoCartaCorrecao.HOMOLOGADA)).thenReturn(20L);

        assertThatThrownBy(() -> service.corrigir(7L, PEDIDO))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(FiscalErrorCode.CARTA_CORRECAO_LIMITE));
        verifyNoInteractions(eventosNfe);
    }
}
