package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.fiscal.AcbrMonitorClient;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarMdfeRequest;
import br.com.cactusdigital.erp.fiscal.dto.EncerrarMdfeRequest;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.service.CteCabecalhoService;
import br.com.cactusdigital.erp.fiscal.service.CteIniBuilder;
import br.com.cactusdigital.erp.fiscal.service.MdfeCabecalhoService;
import br.com.cactusdigital.erp.fiscal.service.MdfeIniBuilder;
import br.com.cactusdigital.erp.fiscal.service.NfceIniBuilder;
import br.com.cactusdigital.erp.fiscal.service.NfseIniBuilder;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalConsumidorService;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalServicoService;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Trava "somente homologação" nos caminhos que passam pelo ACBr Monitor (NFC-e, CT-e, MDF-e emissão/encerramento/
 * cancelamento, NFS-e), com contexto Spring e MySQL reais. O cliente TCP do ACBr é mock: em produção com empresa A3 ele
 * nunca é chamado (422 FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO); em homologação o comando segue. Nenhum certificado real.
 */
@Testcontainers
@SpringBootTest
class TravaSomenteHomologacaoAcbrIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.fiscal.certificados.a3teste.tipo", () -> "WINDOWS_MY");
        registry.add("cactus.fiscal.certificados.a3teste.cn", () -> "EMPRESA FICTICIA");
        registry.add("cactus.fiscal.mdfe.provedor", () -> "acbr");
        registry.add("cactus.fiscal.cte.provedor", () -> "acbr");
    }

    private static final String OK_EVENTO = "OK: \nCStat=135\nXMotivo=Evento registrado\nNProt=123456789012345";

    @MockitoBean AcbrMonitorClient acbr;
    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean LojaVirtualClient lojaVirtualClient;
    @MockitoBean NfceIniBuilder nfceIni;
    @MockitoBean CteIniBuilder cteIni;
    @MockitoBean MdfeIniBuilder mdfeIni;
    @MockitoBean NfseIniBuilder nfseIni;

    @Autowired JdbcTemplate jdbc;
    @Autowired NotaFiscalConsumidorService nfce;
    @Autowired CteCabecalhoService cte;
    @Autowired MdfeCabecalhoService mdfe;
    @Autowired NotaFiscalServicoService nfse;

    @BeforeEach
    void preparar() throws IOException {
        reset(acbr);
        when(acbr.enviarComando(anyString(), anyInt(), any())).thenReturn(OK_EVENTO);
        when(cadastroClient.buscarEmpresa(any())).thenReturn(mock(EmpresaFiscalDTO.class));
        when(nfceIni.construirComando(any(), any(), any(), anyInt())).thenReturn("CMD");
        when(cteIni.construirComando(any(), any(), any(), any(), anyInt())).thenReturn("CMD");
        when(mdfeIni.construirComando(any(), any(), anyInt())).thenReturn("CMD");
        when(mdfeIni.construirComandoEncerramento(any(), any())).thenReturn("CMD");
        when(mdfeIni.construirComandoCancelamento(any(), any())).thenReturn("CMD");
        when(nfseIni.construirComandoAdicionarRps(any(), any(), any(), any())).thenReturn("CMD");
        when(nfseIni.construirComandoEnviarLote(any())).thenReturn("CMD");
    }

    private void empresa(String ambiente) {
        when(cadastroClient.buscarConfiguracaoFiscal(any())).thenReturn(
                new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", ambiente, "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L));
    }

    private static void recusada(Runnable acao) {
        assertThatThrownBy(acao::run).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO);
            assertThat(e.getErrorCode().codigo()).isEqualTo("FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO");
        });
    }

    private void nenhumComando() throws IOException {
        verify(acbr, never()).enviarComando(anyString(), anyInt(), any());
    }

    private long inserir(String sql, Object... args) {
        jdbc.update(sql, args);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long nfceRow(String ambiente) {
        return inserir("""
                INSERT INTO nota_fiscal_consumidor (pedido_id, loja_id, empresa_id, situacao, ambiente, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, 'RASCUNHO', ?, NOW(6), NOW(6))""", System.nanoTime(), ambiente);
    }

    private long cteRow(String ambiente) {
        return inserir("""
                INSERT INTO cte_cabecalho (venda_id, empresa_id, cliente_id, transportadora_id, tomador, situacao, ambiente, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, 1, 'REMETENTE', 'RASCUNHO', ?, NOW(6), NOW(6))""", System.nanoTime(), ambiente);
    }

    private long mdfeRow(String situacao, String ambiente) {
        return inserir("""
                INSERT INTO mdfe_cabecalho (empresa_id, uf, situacao, ambiente, data_emissao, data_criacao, data_atualizacao)
                VALUES (1, 'SP', ?, ?, NOW(6), NOW(6), NOW(6))""", situacao, ambiente);
    }

    private long nfseRow(String ambiente) {
        return inserir("""
                INSERT INTO nota_fiscal_servico (os_abertura_id, empresa_id, cliente_id, situacao, ambiente, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, 'RASCUNHO', ?, NOW(6), NOW(6))""", System.nanoTime(), ambiente);
    }

    // ---- produção bloqueada ----

    @Test
    void nfceEmProducaoComEmpresaA3EhRecusada() throws IOException {
        empresa("PRODUCAO");
        long id = nfceRow("PRODUCAO");
        recusada(() -> nfce.emitir(id));
        nenhumComando();
    }

    @Test
    void cteEmProducaoComEmpresaA3EhRecusado() throws IOException {
        empresa("PRODUCAO");
        long id = cteRow("PRODUCAO");
        recusada(() -> cte.emitir(id));
        nenhumComando();
    }

    @Test
    void mdfeEmissaoEncerramentoECancelamentoEmProducaoSaoRecusados() throws IOException {
        empresa("PRODUCAO");
        long rascunho = mdfeRow("RASCUNHO", "PRODUCAO");
        long autorizada = mdfeRow("AUTORIZADA", "PRODUCAO");
        recusada(() -> mdfe.emitir(rascunho));
        recusada(() -> mdfe.encerrar(autorizada, new EncerrarMdfeRequest(null, 3550308)));
        recusada(() -> mdfe.cancelar(autorizada, new CancelarMdfeRequest("justificativa com mais de quinze caracteres")));
        nenhumComando();
    }

    @Test
    void nfseEmProducaoComEmpresaA3EhRecusada() throws IOException {
        empresa("PRODUCAO");
        long id = nfseRow("PRODUCAO");
        recusada(() -> nfse.emitir(id));
        nenhumComando();
    }

    @Test
    void ambienteCorrenteDaEmpresaEmProducaoBloqueiaMesmoComDocumentoEmHomologacao() throws IOException {
        empresa("PRODUCAO");
        long id = nfceRow("HOMOLOGACAO");
        recusada(() -> nfce.emitir(id));
        nenhumComando();
    }

    // ---- homologação passa ----

    @Test
    void nfceCteNfseEmHomologacaoSeguemParaOAcbr() throws IOException {
        empresa("HOMOLOGACAO");
        nfce.emitir(nfceRow("HOMOLOGACAO"));
        cte.emitir(cteRow("HOMOLOGACAO"));
        nfse.emitir(nfseRow("HOMOLOGACAO"));
        verify(acbr, atLeast(4)).enviarComando(anyString(), anyInt(), any());
    }

    @Test
    void mdfeEmissaoEncerramentoECancelamentoEmHomologacaoSeguemParaOAcbr() throws IOException {
        empresa("HOMOLOGACAO");
        mdfe.emitir(mdfeRow("RASCUNHO", "HOMOLOGACAO"));
        mdfe.encerrar(mdfeRow("AUTORIZADA", "HOMOLOGACAO"), new EncerrarMdfeRequest(null, 3550308));
        mdfe.cancelar(mdfeRow("AUTORIZADA", "HOMOLOGACAO"), new CancelarMdfeRequest("justificativa com mais de quinze caracteres"));
        verify(acbr, times(3)).enviarComando(anyString(), anyInt(), any());
    }
}
