package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.DfeEventoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import br.com.cactusdigital.erp.fiscal.entity.TipoConteudoDfe;
import br.com.cactusdigital.erp.fiscal.repository.DfeDocumentoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.repository.DfeEventoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDistribuido;
import br.com.cactusdigital.erp.fiscal.sefaz.InterpretadorDocumentoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.InterpretadorDocumentoDfeTest;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ArmazenadorDfeTest {

    private static final String CHAVE = InterpretadorDocumentoDfeTest.CHAVE;

    private final DfeDocumentoRecebidoRepository documentoRepository = mock(DfeDocumentoRecebidoRepository.class);
    private final DfeEventoRecebidoRepository eventoRepository = mock(DfeEventoRecebidoRepository.class);
    private final ArmazenadorDfe armazenador = new ArmazenadorDfe(new InterpretadorDocumentoDfe(), documentoRepository, eventoRepository);

    @BeforeEach
    void preparar() {
        when(documentoRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.empty());
    }

    private static DocumentoDistribuido doc(String nsu, String xml) {
        return new DocumentoDistribuido(nsu, "x.xsd", xml);
    }

    @Test
    void resumoNovoEGravadoComoResumoNaoManifestado() {
        boolean novo = armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("1", InterpretadorDocumentoDfeTest.RES_NFE));

        assertThat(novo).isTrue();
        ArgumentCaptor<DfeDocumentoRecebido> salvo = ArgumentCaptor.forClass(DfeDocumentoRecebido.class);
        verify(documentoRepository).save(salvo.capture());
        assertThat(salvo.getValue().getTipoConteudo()).isEqualTo(TipoConteudoDfe.RESUMO);
        assertThat(salvo.getValue().getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.NAO_MANIFESTADA);
        assertThat(salvo.getValue().getChaveAcesso()).isEqualTo(CHAVE);
    }

    @Test
    void mesmoResumoDeNovoNaoDuplica() {
        var existente = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipoConteudo(TipoConteudoDfe.RESUMO).build();
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.of(existente));

        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("9", InterpretadorDocumentoDfeTest.RES_NFE))).isFalse();
        verify(documentoRepository, never()).save(any());
    }

    @Test
    void procNfePromoveOResumoPreservandoAManifestacao() {
        var existente = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipoConteudo(TipoConteudoDfe.RESUMO).situacaoManifestacao(SituacaoManifestacaoDfe.CIENCIA).build();
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.of(existente));

        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("9", InterpretadorDocumentoDfeTest.NFE_PROC))).isTrue();

        assertThat(existente.getTipoConteudo()).isEqualTo(TipoConteudoDfe.COMPLETO);
        assertThat(existente.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.CIENCIA);
        assertThat(existente.getXml()).contains("nfeProc");
        assertThat(existente.getCnpjEmitente()).isEqualTo("11222333000181");
    }

    @Test
    void resumoNuncaRebaixaUmProcNfe() {
        var existente = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipoConteudo(TipoConteudoDfe.COMPLETO).xml("<nfeProc/>").build();
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.of(existente));

        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("9", InterpretadorDocumentoDfeTest.RES_NFE))).isFalse();
        assertThat(existente.getXml()).isEqualTo("<nfeProc/>");
    }

    @Test
    void eventoRepetidoPorNsuNaoDuplica() {
        when(eventoRepository.existsByEmpresaIdAndAmbienteAndNsu(1L, AmbienteFiscal.HOMOLOGACAO, "5")).thenReturn(true);

        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("5", InterpretadorDocumentoDfeTest.RES_EVENTO))).isFalse();
        verify(eventoRepository, never()).save(any());
    }

    @Test
    void eventoDeCancelamentoMarcaANfeComoCancelada() {
        var nfe = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipoConteudo(TipoConteudoDfe.RESUMO).situacaoNfe(SituacaoNfeRecebida.AUTORIZADA).build();
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.of(nfe));

        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("5", InterpretadorDocumentoDfeTest.RES_EVENTO))).isTrue();

        assertThat(nfe.getSituacaoNfe()).isEqualTo(SituacaoNfeRecebida.CANCELADA);
        ArgumentCaptor<DfeEventoRecebido> evento = ArgumentCaptor.forClass(DfeEventoRecebido.class);
        verify(eventoRepository).save(evento.capture());
        assertThat(evento.getValue().getTipoEvento()).isEqualTo("110111");
    }

    @Test
    void eventoDeCienciaFeitoForaPreencheNfeSemManifestacao() {
        var nfe = DfeDocumentoRecebido.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).chaveAcesso(CHAVE)
                .tipoConteudo(TipoConteudoDfe.RESUMO).build();
        when(documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(1L, AmbienteFiscal.HOMOLOGACAO, CHAVE)).thenReturn(Optional.of(nfe));

        armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("6", InterpretadorDocumentoDfeTest.PROC_EVENTO));

        assertThat(nfe.getSituacaoManifestacao()).isEqualTo(SituacaoManifestacaoDfe.CIENCIA);
    }

    @Test
    void leiauteDesconhecidoEIgnorado() {
        assertThat(armazenador.armazenar(1L, AmbienteFiscal.HOMOLOGACAO, doc("7", "<outra xmlns=\"http://www.portalfiscal.inf.br/nfe\"/>"))).isFalse();
        verify(documentoRepository, never()).save(any());
    }
}
