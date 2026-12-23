package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe.classes.distribuicao.NFDistribuicaoDFeLote;
import com.fincatto.documentofiscal.nfe.classes.distribuicao.NFDistribuicaoDocumentoZip;
import com.fincatto.documentofiscal.nfe.classes.distribuicao.NFDistribuicaoIntRetorno;
import com.fincatto.documentofiscal.nfe400.webservices.WSFacade;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A biblioteca ({@link WSFacade}) é mockada: confere os parâmetros enviados e a leitura do retorno, sem rede nem certificado. */
class SefazDistribuicaoDfeTest {

    private final NFeConfig config = mock(NFeConfig.class);
    private final NfeConfigFactory configFactory = mock(NfeConfigFactory.class);
    private final WSFacade facade = mock(WSFacade.class);
    private final ExecutorWsFacade executor = spy(new ExecutorWsFacade());
    private final EmpresaFiscalDTO empresa = new EmpresaFiscalDTO(1L, "EMPRESA DE TESTE", null, "99.888.777/0001-66", "123", "3", null,
            null, null, null, null, null, null, "SP", 3550308, 35);
    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    private SefazDistribuicaoDfe sefaz;

    @BeforeEach
    void preparar() throws Exception {
        when(configFactory.criar(any(), any(), any())).thenReturn(config);
        doReturn(facade).when(executor).criarFacade(any());
        sefaz = new SefazDistribuicaoDfe(configFactory, executor);
    }

    @Test
    void distNsuEnviaCnpjSoComDigitosEOUltimoNsuELeOsDocumentos() throws Exception {
        String xml = "<resNFe xmlns=\"http://www.portalfiscal.inf.br/nfe\"><chNFe>1</chNFe></resNFe>";
        when(facade.consultarDistribuicaoDFe("99888777000166", DFUnidadeFederativa.SP, null, null, "000000000000010"))
                .thenReturn(retorno("138", "Documento(s) localizado(s)", "000000000000012", "000000000000020", doc("000000000000012", xml)));

        RetornoDistribuicaoDfe resultado = sefaz.consultarPorUltimoNsu(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, "000000000000010");

        assertThat(resultado.codigoStatus()).isEqualTo("138");
        assertThat(resultado.ultimoNsu()).isEqualTo("000000000000012");
        assertThat(resultado.maximoNsu()).isEqualTo("000000000000020");
        assertThat(resultado.documentos()).singleElement().satisfies(d -> {
            assertThat(d.nsu()).isEqualTo("000000000000012");
            assertThat(d.schema()).isEqualTo("resNFe_v1.01.xsd");
            assertThat(d.xml()).isEqualTo(xml);
        });
        verify(configFactory).criar(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao);
    }

    @Test
    void consNsuEConsChNfeUsamOsParametrosCertos() throws Exception {
        when(facade.consultarDistribuicaoDFe(any(), any(), any(), any(), any())).thenReturn(retorno("137", "Nenhum documento localizado", "000000000000000", "000000000000000"));

        RetornoDistribuicaoDfe vazio = sefaz.consultarPorNsu(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, "000000000000007");
        sefaz.consultarPorChave(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, "35261011222333000181550010000000101234567890");

        assertThat(vazio.codigoStatus()).isEqualTo("137");
        assertThat(vazio.documentos()).isEmpty();
        verify(facade).consultarDistribuicaoDFe("99888777000166", DFUnidadeFederativa.SP, null, "000000000000007", null);
        verify(facade).consultarDistribuicaoDFe("99888777000166", DFUnidadeFederativa.SP, "35261011222333000181550010000000101234567890", null, null);
    }

    @Test
    void falhaDeRedeViraFalhaDeComunicacaoSemRetry() throws Exception {
        when(facade.consultarDistribuicaoDFe(any(), any(), any(), any(), any())).thenThrow(new java.io.IOException("timeout"));

        assertThatThrownBy(() -> sefaz.consultarPorUltimoNsu(AmbienteFiscal.HOMOLOGACAO, empresa, configuracao, "000000000000000"))
                .isInstanceOf(FalhaComunicacaoSefazException.class);
        verify(facade, org.mockito.Mockito.times(1)).consultarDistribuicaoDFe(any(), any(), isNull(), isNull(), any());
    }

    private static NFDistribuicaoIntRetorno retorno(String status, String motivo, String ultNsu, String maxNsu, NFDistribuicaoDocumentoZip... docs) {
        NFDistribuicaoIntRetorno r = new NFDistribuicaoIntRetorno();
        r.setCodigoStatusReposta(status);
        r.setUltimoNSU(ultNsu);
        r.setMaximoNSU(maxNsu);
        if (docs.length > 0) {
            r.setLote(new NFDistribuicaoDFeLote().setDocZip(List.of(docs)));
        }
        return r;
    }

    private static NFDistribuicaoDocumentoZip doc(String nsu, String xml) throws Exception {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(saida)) {
            gzip.write(xml.getBytes(StandardCharsets.UTF_8));
        }
        return new NFDistribuicaoDocumentoZip().setNsu(nsu).setSchema("resNFe_v1.01.xsd")
                .setValue(Base64.getEncoder().encodeToString(saida.toByteArray()));
    }
}
