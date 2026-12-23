package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.DfeControleNsuRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DfeProperties;
import br.com.cactusdigital.erp.fiscal.sefaz.DistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDistribuido;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoDistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** Controle de NSU: avanço só para frente, intervalo mínimo de 1h após 137/656, limite de lotes e trava antes de tudo. */
class DistribuicaoDfeServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-23T12:00:00Z");

    private final CadastroClient cadastroClient = mock(CadastroClient.class);
    private final TravaSomenteHomologacao trava = mock(TravaSomenteHomologacao.class);
    private final DistribuicaoDfe distribuicao = mock(DistribuicaoDfe.class);
    private final DfeControleNsuRepository controleRepository = mock(DfeControleNsuRepository.class);
    private final ArmazenadorDfe armazenador = mock(ArmazenadorDfe.class);
    private final Clock relogio = Clock.fixed(AGORA, ZoneOffset.UTC);
    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    private final EmpresaFiscalDTO empresa = mock(EmpresaFiscalDTO.class);
    private DfeControleNsu controle;
    private DistribuicaoDfeService service;

    @BeforeEach
    void preparar() {
        controle = DfeControleNsu.builder().empresaId(1L).ambiente(AmbienteFiscal.HOMOLOGACAO).build();
        when(cadastroClient.buscarConfiguracaoFiscal(1L)).thenReturn(configuracao);
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(empresa);
        when(controleRepository.buscarParaAtualizar(1L, AmbienteFiscal.HOMOLOGACAO)).thenReturn(Optional.of(controle));
        when(controleRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(armazenador.armazenar(any(), any(), any())).thenReturn(true);
        service = novoServico(new DfeProperties(null, null, 3, null));
    }

    private DistribuicaoDfeService novoServico(DfeProperties properties) {
        return new DistribuicaoDfeService(cadastroClient, trava, distribuicao, controleRepository, armazenador, properties, relogio);
    }

    @Test
    void documentosLocalizadosAvancamONsuEContinuamAteOMaximo() {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), eq("000000000000000")))
                .thenReturn(retorno("138", "000000000000002", "000000000000004", doc("000000000000001"), doc("000000000000002")));
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), eq("000000000000002")))
                .thenReturn(retorno("138", "000000000000004", "000000000000004", doc("000000000000003"), doc("000000000000004")));

        var resposta = service.consultarNovos(1L);

        assertThat(resposta.lotesConsultados()).isEqualTo(2);
        assertThat(resposta.documentosRecebidos()).isEqualTo(4);
        assertThat(resposta.documentosNovos()).isEqualTo(4);
        assertThat(controle.getUltimoNsu()).isEqualTo("000000000000004");
        // Chegou ao máximo: nada novo agora, então espera 1h antes de perguntar de novo.
        assertThat(controle.getProximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofHours(1)));
    }

    @Test
    void naoPassaDoLimiteDeLotesENaoBloqueiaQuandoAindaHaNsu() {
        service = novoServico(new DfeProperties(null, null, 2, null));
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), anyString()))
                .thenReturn(retorno("138", "000000000000010", "000000000000100", doc("000000000000010")))
                .thenReturn(retorno("138", "000000000000020", "000000000000100", doc("000000000000020")));

        var resposta = service.consultarNovos(1L);

        assertThat(resposta.lotesConsultados()).isEqualTo(2);
        verify(distribuicao, times(2)).consultarPorUltimoNsu(any(), any(), any(), anyString());
        assertThat(controle.getUltimoNsu()).isEqualTo("000000000000020");
        assertThat(controle.getProximaConsultaApos()).isNull();
    }

    @Test
    void nenhumDocumento137BloqueiaPorUmaHora() {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("137", "000000000000000", "000000000000000"));

        var resposta = service.consultarNovos(1L);

        assertThat(resposta.codigoStatus()).isEqualTo("137");
        assertThat(resposta.proximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofHours(1)));
        assertThat(controle.getUltimoCodigoStatus()).isEqualTo("137");
    }

    @Test
    void consumoIndevido656BloqueiaPorUmaHoraEGuardaOUltNsuDevolvido() {
        controle.setUltimoNsu("000000000000005");
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("656", "000000000000009", "000000000000009"));

        var resposta = service.consultarNovos(1L);

        assertThat(resposta.codigoStatus()).isEqualTo("656");
        assertThat(controle.getProximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofHours(1)));
        assertThat(controle.getUltimoNsu()).isEqualTo("000000000000009");
        verify(distribuicao, times(1)).consultarPorUltimoNsu(any(), any(), any(), any());
    }

    @Test
    void qualquerOutraRejeicaoTambemEsperaOIntervaloMinimo() {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("589", null, null));

        service.consultarNovos(1L);

        assertThat(controle.getProximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofHours(1)));
    }

    @Test
    void ultNsuMenorQueOGuardadoNuncaFazOControleRecuar() {
        controle.setUltimoNsu("000000000000050");
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("137", "000000000000007", "000000000000050"));

        service.consultarNovos(1L);

        assertThat(controle.getUltimoNsu()).isEqualTo("000000000000050");
    }

    @Test
    void configuracaoMenorQueUmaHoraEElevadaAoPiso() {
        var properties = new DfeProperties(Duration.ofMinutes(1), null, null, null);

        assertThat(properties.intervaloMinimoConsulta()).isEqualTo(Duration.ofHours(1));
        assertThat(properties.agendamento().habilitado()).isFalse();
    }

    @Test
    void dentroDoIntervaloNaoConsultaASefaz() {
        controle.setProximaConsultaApos(AGORA.plusSeconds(1800));
        controle.setUltimoCodigoStatus("137");

        assertThatThrownBy(() -> service.consultarNovos(1L)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DFE_CONSULTA_AGUARDAR));
        assertThatThrownBy(() -> service.consultarChave(1L, "35261011222333000181550010000000101234567890")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.consultarNsu(1L, "7")).isInstanceOf(BusinessException.class);
        verifyNoInteractions(distribuicao);
    }

    @Test
    void depoisDoIntervaloConsultaDeNovo() {
        controle.setProximaConsultaApos(AGORA.minusSeconds(1));
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("137", "000000000000000", "000000000000000"));

        service.consultarNovos(1L);

        verify(distribuicao).consultarPorUltimoNsu(any(), any(), any(), any());
    }

    @Test
    void falhaDeComunicacaoEsperaSemRepetirENaoAvancaNsu() {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenThrow(new FalhaComunicacaoSefazException(null, new java.io.IOException("timeout")));

        assertThatThrownBy(() -> service.consultarNovos(1L)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ));

        verify(distribuicao, times(1)).consultarPorUltimoNsu(any(), any(), any(), any());
        assertThat(controle.getUltimoNsu()).isEqualTo(DfeControleNsu.NSU_INICIAL);
        assertThat(controle.getProximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofMinutes(10)));
        verify(controleRepository).save(controle);
    }

    @Test
    void trava_recusaProducaoComA3_antesDeQualquerAcessoAoBancoOuASefaz() {
        when(cadastroClient.buscarConfiguracaoFiscal(1L)).thenReturn(new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "PRODUCAO",
                "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L));
        org.mockito.Mockito.doThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO))
                .when(trava).verificar(any(), eq(AmbienteFiscal.PRODUCAO));

        assertThatThrownBy(() -> service.consultarNovos(1L)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        assertThatThrownBy(() -> service.consultarChave(1L, "35261011222333000181550010000000101234567890")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.consultarNsu(1L, "1")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.definirAgendamento(1L, true)).isInstanceOf(BusinessException.class);

        verifyNoInteractions(distribuicao, controleRepository, armazenador);
    }

    @Test
    void travaEhChamadaAntesDeLerOControle() {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("137", "000000000000000", "000000000000000"));

        service.consultarNovos(1L);

        InOrder ordem = inOrder(trava, controleRepository, distribuicao);
        ordem.verify(trava).verificar(configuracao, AmbienteFiscal.HOMOLOGACAO);
        ordem.verify(controleRepository).buscarParaAtualizar(1L, AmbienteFiscal.HOMOLOGACAO);
        ordem.verify(distribuicao).consultarPorUltimoNsu(any(), any(), any(), any());
    }

    @Test
    void consultaPorChaveNaoMexeNoUltimoNsuEGuardaOsDocumentos() {
        controle.setUltimoNsu("000000000000030");
        when(distribuicao.consultarPorChave(any(), any(), any(), eq("35261011222333000181550010000000101234567890")))
                .thenReturn(retorno("138", "000000000000999", "000000000000999", doc("000000000000999")));

        var resposta = service.consultarChave(1L, "35261011222333000181550010000000101234567890");

        assertThat(resposta.documentosNovos()).isEqualTo(1);
        assertThat(controle.getUltimoNsu()).isEqualTo("000000000000030");
        assertThat(controle.getProximaConsultaApos()).isNull();
    }

    @Test
    void consultaPontualCom656BloqueiaAsProximas() {
        when(distribuicao.consultarPorChave(any(), any(), any(), any())).thenReturn(retorno("656", "000000000000000", "000000000000000"));

        service.consultarChave(1L, "35261011222333000181550010000000101234567890");

        assertThat(controle.getProximaConsultaApos()).isEqualTo(AGORA.plus(Duration.ofHours(1)));
    }

    @Test
    void documentoRepetidoNaoContaComoNovo() {
        when(armazenador.armazenar(any(), any(), any())).thenReturn(false);
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any())).thenReturn(retorno("138", "000000000000001", "000000000000001", doc("000000000000001")));

        var resposta = service.consultarNovos(1L);

        assertThat(resposta.documentosRecebidos()).isEqualTo(1);
        assertThat(resposta.documentosNovos()).isZero();
        verify(armazenador, never()).armazenar(eq(2L), any(), any());
    }

    private static DocumentoDistribuido doc(String nsu) {
        return new DocumentoDistribuido(nsu, "resNFe_v1.01.xsd", "<resNFe/>");
    }

    private static RetornoDistribuicaoDfe retorno(String status, String ultNsu, String maxNsu, DocumentoDistribuido... docs) {
        return new RetornoDistribuicaoDfe(status, "motivo " + status, ultNsu, maxNsu, List.of(docs));
    }
}
