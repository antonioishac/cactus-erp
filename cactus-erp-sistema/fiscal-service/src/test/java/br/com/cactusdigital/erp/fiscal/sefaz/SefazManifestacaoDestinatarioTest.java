package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFEnviaEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFInfoEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.manifestacaodestinatario.NFTipoEventoManifestacaoDestinatario;
import com.fincatto.documentofiscal.nfe400.webservices.WSFacade;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SefazManifestacaoDestinatarioTest {

    private static final String CHAVE = "35261011222333000181550010000000101234567890";

    private final NfeConfigFactory configFactory = mock(NfeConfigFactory.class);
    private final WSFacade facade = mock(WSFacade.class);
    private final ExecutorWsFacade executor = spy(new ExecutorWsFacade());
    private final EmpresaFiscalDTO empresa = new EmpresaFiscalDTO(1L, "EMPRESA DE TESTE", null, "99.888.777/0001-66", "123", "3", null,
            null, null, null, null, null, null, "SP", 3550308, 35);
    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    private SefazManifestacaoDestinatario sefaz;

    @BeforeEach
    void preparar() throws Exception {
        when(configFactory.criar(any(), any(), any())).thenReturn(mock(NFeConfig.class));
        doReturn(facade).when(executor).criarFacade(any());
        sefaz = new SefazManifestacaoDestinatario(configFactory, executor);
    }

    @Test
    void cienciaVaiSemJustificativaEComCnpjSoDigitos() throws Exception {
        when(facade.manifestaDestinatarioNota(any(), any(), any(), any())).thenReturn(lote(128, 135, "Evento registrado e vinculado a NF-e"));

        RetornoEventoSefaz retorno = sefaz.manifestar(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, CHAVE, TipoManifestacao.CIENCIA, "ignorada");

        assertThat(retorno.homologado()).isTrue();
        assertThat(retorno.codigoStatus()).isEqualTo("135");
        assertThat(retorno.protocolo()).isEqualTo("891260000000001");
        verify(facade).manifestaDestinatarioNota(CHAVE, NFTipoEventoManifestacaoDestinatario.CIENCIA_DA_EMISSAO, null, "99888777000166");
    }

    @Test
    void operacaoNaoRealizadaLevaAJustificativa() throws Exception {
        when(facade.manifestaDestinatarioNota(any(), any(), any(), any())).thenReturn(lote(128, 135, "ok"));

        sefaz.manifestar(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, CHAVE, TipoManifestacao.NAO_REALIZADA, "Mercadoria nao foi entregue");

        verify(facade).manifestaDestinatarioNota(CHAVE, NFTipoEventoManifestacaoDestinatario.OPERACAO_NAO_REALIZADA, "Mercadoria nao foi entregue", "99888777000166");
    }

    @Test
    void mapeiaOsQuatroTiposParaOsCodigosDaBiblioteca() {
        for (TipoManifestacao tipo : TipoManifestacao.values()) {
            assertThat(SefazManifestacaoDestinatario.tipoDaBiblioteca(tipo).getCodigo()).isEqualTo(tipo.codigo());
        }
    }

    @Test
    void duplicidade573ContaComoJaRegistrado() {
        assertThat(SefazManifestacaoDestinatario.interpretar(lote(128, 573, "Rejeicao: Duplicidade de evento")).homologado()).isTrue();
    }

    @Test
    void rejeicaoDoEventoOuDoLoteNaoHomologa() {
        assertThat(SefazManifestacaoDestinatario.interpretar(lote(128, 650, "Rejeicao: evento invalido")).homologado()).isFalse();
        RetornoEventoSefaz lote = SefazManifestacaoDestinatario.interpretar(lote(215, 0, "Rejeicao: falha no schema"));
        assertThat(lote.homologado()).isFalse();
        assertThat(lote.codigoStatus()).isEqualTo("215");
    }

    private static NFEnviaEventoRetorno lote(int statusLote, int statusEvento, String motivo) {
        NFEnviaEventoRetorno lote = new NFEnviaEventoRetorno();
        lote.setCodigoStatusReposta(statusLote);
        lote.setMotivo(motivo);
        if (statusLote == 128) {
            NFInfoEventoRetorno info = new NFInfoEventoRetorno();
            info.setCodigoStatus(statusEvento);
            info.setMotivo(motivo);
            info.setNumeroProtocolo("891260000000001");
            info.setDataHoraRegistro(ZonedDateTime.parse("2026-12-23T10:00:00-03:00"));
            NFEventoRetorno evento = new NFEventoRetorno();
            evento.setInfoEventoRetorno(info);
            lote.setEventoRetorno(List.of(evento));
        }
        return lote;
    }
}
