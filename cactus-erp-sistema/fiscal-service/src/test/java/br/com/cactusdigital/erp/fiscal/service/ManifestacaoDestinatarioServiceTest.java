package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.ManifestarDfeRequest;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.DfeManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoRegistroManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.DfeDocumentoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.repository.DfeManifestacaoRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.ManifestacaoDestinatario;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ManifestacaoDestinatarioServiceTest {

    private static final String CHAVE = "35261011222333000181550010000000101234567890";

    private final DfeDocumentoRecebidoRepository documentoRepository = mock(DfeDocumentoRecebidoRepository.class);
    private final DfeManifestacaoRepository repository = mock(DfeManifestacaoRepository.class);
    private final CadastroClient cadastroClient = mock(CadastroClient.class);
    private final ManifestacaoDestinatario manifestacao = mock(ManifestacaoDestinatario.class);
    private final TravaSomenteHomologacao trava = mock(TravaSomenteHomologacao.class);
    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    private final EmpresaFiscalDTO empresa = mock(EmpresaFiscalDTO.class);
    private DfeDocumentoRecebido documento;
    private ManifestacaoDestinatarioService service;

    @BeforeEach
    void preparar() {
        documento = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE).nsu("1").build();
        documento.setId(5L);
        when(documentoRepository.buscarParaAtualizar(5L)).thenReturn(Optional.of(documento));
        when(cadastroClient.buscarConfiguracaoFiscal(1L)).thenReturn(configuracao);
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(empresa);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(repository.findByEmpresaIdAndAmbienteAndChaveAcessoAndTipoAndSituacao(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        service = new ManifestacaoDestinatarioService(documentoRepository, repository, cadastroClient, manifestacao, trava);
    }

    private void sefazRegistra(TipoManifestacao tipo) {
        when(manifestacao.manifestar(any(), any(), any(), eq(CHAVE), eq(tipo), any()))
                .thenReturn(new RetornoEventoSefaz(true, "135", "Evento registrado e vinculado a NF-e", "891260000000001", Instant.parse("2026-12-23T13:00:00Z"), "<retEnvEvento/>"));
    }

    @Test
    void cienciaRegistradaAtualizaASituacaoDoDocumento() {
        sefazRegistra(TipoManifestacao.CIENCIA);

        var resultado = service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CIENCIA, "ignorada"));

        assertThat(resultado.criada()).isTrue();
        assertThat(resultado.manifestacao().situacao()).isEqualTo(SituacaoRegistroManifestacao.REGISTRADA);
        assertThat(resultado.manifestacao().codigoEvento()).isEqualTo("210210");
        assertThat(resultado.manifestacao().justificativa()).isNull();
        assertThat(documento.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.CIENCIA);
        ArgumentCaptor<DfeManifestacao> salvo = ArgumentCaptor.forClass(DfeManifestacao.class);
        verify(repository).save(salvo.capture());
        assertThat(salvo.getValue().getRegistrada()).isEqualTo((short) 1);
    }

    @Test
    void repetirManifestacaoJaRegistradaNaoFalaComASefaz() {
        var anterior = DfeManifestacao.builder().documentoId(5L).empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipo(TipoManifestacao.CONFIRMACAO).situacao(SituacaoRegistroManifestacao.REGISTRADA).registrada((short) 1).build();
        when(repository.findByEmpresaIdAndAmbienteAndChaveAcessoAndTipoAndSituacao(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE,
                TipoManifestacao.CONFIRMACAO, SituacaoRegistroManifestacao.REGISTRADA)).thenReturn(Optional.of(anterior));
        documento.setSituacaoManifestacao(SituacaoManifestacaoDfe.CONFIRMADA);

        var resultado = service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CONFIRMACAO, null));

        assertThat(resultado.criada()).isFalse();
        verifyNoInteractions(manifestacao);
        verify(repository, never()).save(any());
    }

    @Test
    void naoRealizadaExigeJustificativaDe15a255Caracteres() {
        for (String justificativa : new String[] {null, "", "curta", "x".repeat(256)}) {
            assertThatThrownBy(() -> service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.NAO_REALIZADA, justificativa)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DFE_MANIFESTACAO_JUSTIFICATIVA));
        }
        verifyNoInteractions(manifestacao);
    }

    @Test
    void naoRealizadaComJustificativaValidaVaiTrimada() {
        sefazRegistra(TipoManifestacao.NAO_REALIZADA);

        service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.NAO_REALIZADA, "  Mercadoria nao foi entregue  "));

        verify(manifestacao).manifestar(any(), any(), any(), eq(CHAVE), eq(TipoManifestacao.NAO_REALIZADA), eq("Mercadoria nao foi entregue"));
        assertThat(documento.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.NAO_REALIZADA);
    }

    @Test
    void depoisDeConclusivaNenhumaOutraEAceita() {
        documento.setSituacaoManifestacao(SituacaoManifestacaoDfe.CONFIRMADA);

        assertThatThrownBy(() -> service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.DESCONHECIMENTO, null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CIENCIA, null)))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(manifestacao);
    }

    @Test
    void confirmacaoDepoisDaCienciaEPermitida() {
        documento.setSituacaoManifestacao(SituacaoManifestacaoDfe.CIENCIA);
        sefazRegistra(TipoManifestacao.CONFIRMACAO);

        service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CONFIRMACAO, null));

        assertThat(documento.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.CONFIRMADA);
    }

    @Test
    void rejeicaoFicaRegistradaMasNaoMudaOStatusNemTravaNovaTentativa() {
        when(manifestacao.manifestar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new RetornoEventoSefaz(false, "650", "Rejeicao: evento invalido", null, null, "<retEnvEvento/>"));

        var resultado = service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CIENCIA, null));

        assertThat(resultado.manifestacao().situacao()).isEqualTo(SituacaoRegistroManifestacao.REJEITADA);
        assertThat(documento.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.NAO_MANIFESTADA);
        ArgumentCaptor<DfeManifestacao> salvo = ArgumentCaptor.forClass(DfeManifestacao.class);
        verify(repository).save(salvo.capture());
        assertThat(salvo.getValue().getRegistrada()).isNull();
    }

    @Test
    void falhaDeComunicacaoNaoGravaNada() {
        when(manifestacao.manifestar(any(), any(), any(), any(), any(), any())).thenThrow(new FalhaComunicacaoSefazException(null, new java.io.IOException("x")));

        assertThatThrownBy(() -> service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CIENCIA, null)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ));
        verify(repository, never()).save(any());
    }

    @Test
    void travaDeHomologacaoBarraAntesDeEnviar() {
        doThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO)).when(trava).verificar(any(), any());

        assertThatThrownBy(() -> service.manifestar(5L, new ManifestarDfeRequest(TipoManifestacao.CIENCIA, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verifyNoInteractions(manifestacao);
        verify(repository, never()).save(any());
    }
}
