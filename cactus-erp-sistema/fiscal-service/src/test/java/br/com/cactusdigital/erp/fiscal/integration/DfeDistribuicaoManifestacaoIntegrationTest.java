package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.sefaz.DistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDistribuido;
import br.com.cactusdigital.erp.fiscal.sefaz.InterpretadorDocumentoDfeTest;
import br.com.cactusdigital.erp.fiscal.sefaz.ManifestacaoDestinatario;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoDistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import br.com.cactusdigital.erp.fiscal.service.DfeAgendamento;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * A3-07 / HML-DFE-01/02 de ponta a ponta no contexto real (HTTP, Flyway V17, MySQL): idempotência dos documentos,
 * intervalo mínimo de consulta, manifestação idempotente por chave+tipo e a trava somente-homologação (produção com
 * alias A3 → 422 sem tocar na SEFAZ). Os clientes SEFAZ são mocks: sem certificado, sem PIN, sem rede.
 */
@Testcontainers
@SpringBootTest
class DfeDistribuicaoManifestacaoIntegrationTest {

    private static final String CHAVE = InterpretadorDocumentoDfeTest.CHAVE;

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.fiscal.certificados.a3teste.tipo", () -> "WINDOWS_MY");
        registry.add("cactus.fiscal.certificados.a3teste.cn", () -> "EMPRESA FICTICIA");
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean VendaClient vendaClient;
    @MockitoBean DistribuicaoDfe distribuicao;
    @MockitoBean ManifestacaoDestinatario manifestacao;

    @Autowired WebApplicationContext contexto;
    @Autowired ApplicationContext aplicacao;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;

    private static RequestPostProcessor usuario(String... autoridades) {
        return jwt().authorities(java.util.Arrays.stream(autoridades).map(SimpleGrantedAuthority::new)
                .toArray(org.springframework.security.core.GrantedAuthority[]::new));
    }

    private static RequestPostProcessor gerente() {
        return usuario("FISCAL_CONSULTAR", "FISCAL_GERENCIAR");
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        for (String tabela : List.of("dfe_manifestacao", "dfe_evento_recebido", "dfe_documento_recebido", "dfe_controle_nsu")) {
            jdbc.update("DELETE FROM " + tabela);
        }
        org.mockito.Mockito.reset(distribuicao, manifestacao);
        configurarEmpresa("HOMOLOGACAO");
    }

    private void configurarEmpresa(String ambiente) {
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(mock(EmpresaFiscalDTO.class));
        when(cadastroClient.buscarConfiguracaoFiscal(1L)).thenReturn(
                new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", ambiente, "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L));
    }

    private static DocumentoDistribuido resumo(String nsu) {
        return new DocumentoDistribuido(nsu, "resNFe_v1.01.xsd", InterpretadorDocumentoDfeTest.RES_NFE);
    }

    private static DocumentoDistribuido completo(String nsu) {
        return new DocumentoDistribuido(nsu, "procNFe_v4.00.xsd", InterpretadorDocumentoDfeTest.NFE_PROC);
    }

    private void consultar() throws Exception {
        mvc.perform(post("/api/v1/dfe/consultas").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1}"));
    }

    @Test
    void jobAgendadoNaoExisteSemHabilitacaoExplicita() {
        assertThat(aplicacao.getBeanNamesForType(DfeAgendamento.class)).isEmpty();
    }

    @Test
    void consultaGuardaDocumentoENsuEBloqueiaANovaConsultaPorUmaHora() throws Exception {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), eq("000000000000000")))
                .thenReturn(new RetornoDistribuicaoDfe("138", "Documento(s) localizado(s)", "000000000000001", "000000000000001", List.of(resumo("000000000000001"))));

        mvc.perform(post("/api/v1/dfe/consultas").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoStatus").value("138"))
                .andExpect(jsonPath("$.documentosNovos").value(1))
                .andExpect(jsonPath("$.ultimoNsu").value("000000000000001"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dfe_documento_recebido", Integer.class)).isEqualTo(1);
        // Segunda consulta imediata: 429 e a SEFAZ não é chamada de novo.
        mvc.perform(post("/api/v1/dfe/consultas").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("FISCAL_DFE_CONSULTA_AGUARDAR"));
        verify(distribuicao, times(1)).consultarPorUltimoNsu(any(), any(), any(), any());

        mvc.perform(get("/api/v1/dfe/controle").param("empresaId", "1").with(gerente()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ultimoNsu").value("000000000000001"))
                .andExpect(jsonPath("$.proximaConsultaApos").exists());
    }

    @Test
    void repetirOMesmoDocumentoNaoDuplicaEOProcNfePromoveOResumo() throws Exception {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any()))
                .thenReturn(new RetornoDistribuicaoDfe("138", "ok", "000000000000001", "000000000000001", List.of(resumo("000000000000001"))))
                .thenReturn(new RetornoDistribuicaoDfe("138", "ok", "000000000000001", "000000000000001", List.of(resumo("000000000000001"))))
                .thenReturn(new RetornoDistribuicaoDfe("138", "ok", "000000000000002", "000000000000002", List.of(completo("000000000000002"))));

        consultar();
        liberarConsulta();
        consultar(); // mesmo NSU devolvido de novo: nada novo
        liberarConsulta();
        consultar(); // procNFe da mesma chave

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dfe_documento_recebido", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT tipo_conteudo FROM dfe_documento_recebido", String.class)).isEqualTo("COMPLETO");
        assertThat(jdbc.queryForObject("SELECT ultimo_nsu FROM dfe_controle_nsu", String.class)).isEqualTo("000000000000002");
    }

    @Test
    void semDocumentos137NaoMartelaASefaz() throws Exception {
        when(distribuicao.consultarPorUltimoNsu(any(), any(), any(), any()))
                .thenReturn(new RetornoDistribuicaoDfe("137", "Nenhum documento localizado", "000000000000000", "000000000000000", List.of()));

        consultar();
        consultar();
        consultar();

        verify(distribuicao, times(1)).consultarPorUltimoNsu(any(), any(), any(), any());
    }

    @Test
    void manifestacaoEIdempotenteERejeicaoNaoTravaNovaTentativa() throws Exception {
        long documentoId = inserirDocumento();
        when(manifestacao.manifestar(any(), any(), any(), eq(CHAVE), any(), any()))
                .thenReturn(new RetornoEventoSefaz(false, "650", "Rejeicao", null, null, "<x/>"))
                .thenReturn(new RetornoEventoSefaz(false, "650", "Rejeicao", null, null, "<x/>"))
                .thenReturn(new RetornoEventoSefaz(true, "135", "Evento registrado e vinculado a NF-e", "891260000000001", Instant.now(), "<ok/>"));
        String url = "/api/v1/dfe/documentos/" + documentoId + "/manifestacoes";
        String ciencia = "{\"tipo\":\"CIENCIA\"}";

        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(ciencia))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.situacao").value("REJEITADA"));
        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(ciencia))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.situacao").value("REJEITADA"));
        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(ciencia))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.situacao").value("REGISTRADA")).andExpect(jsonPath("$.codigoEvento").value("210210"));
        // Quarta vez: já registrada, 200 e nenhuma chamada nova à SEFAZ.
        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(ciencia))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("REGISTRADA"));

        verify(manifestacao, times(3)).manifestar(any(), any(), any(), any(), any(), any());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dfe_manifestacao WHERE situacao = 'REGISTRADA'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dfe_manifestacao WHERE situacao = 'REJEITADA'", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT situacao_manifestacao FROM dfe_documento_recebido WHERE id = ?", String.class, documentoId)).isEqualTo("CIENCIA");

        mvc.perform(get(url).with(gerente())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void conclusivaDepoisDeOutraConclusivaDa409EJustificativaCurtaDa422() throws Exception {
        long documentoId = inserirDocumento();
        when(manifestacao.manifestar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new RetornoEventoSefaz(true, "135", "ok", "891260000000002", Instant.now(), "<ok/>"));
        String url = "/api/v1/dfe/documentos/" + documentoId + "/manifestacoes";

        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"NAO_REALIZADA\",\"justificativa\":\"curta\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("FISCAL_DFE_MANIFESTACAO_JUSTIFICATIVA"));
        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"CONFIRMACAO\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post(url).with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"DESCONHECIMENTO\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("FISCAL_DFE_MANIFESTACAO_CONFLITO"));
    }

    @Test
    void producaoComAliasA3Da422SemTocarNaSefazNemNoBanco() throws Exception {
        configurarEmpresa("PRODUCAO");
        long documentoId = inserirDocumento("PRODUCAO");

        mvc.perform(post("/api/v1/dfe/consultas").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO"));
        mvc.perform(post("/api/v1/dfe/consultas/nsu").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1,\"nsu\":\"7\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/dfe/consultas/chave").with(gerente()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":1,\"chaveAcesso\":\"" + CHAVE + "\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/dfe/documentos/" + documentoId + "/manifestacoes").with(gerente()).contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"CIENCIA\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO"));

        verifyNoInteractions(distribuicao, manifestacao);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dfe_controle_nsu", Integer.class)).isZero();
        verify(manifestacao, never()).manifestar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void permissoesConsultarNaoGerencia() throws Exception {
        mvc.perform(post("/api/v1/dfe/consultas").with(usuario("FISCAL_CONSULTAR")).contentType(MediaType.APPLICATION_JSON).content("{\"empresaId\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/dfe/documentos").with(usuario("FISCAL_CONSULTAR"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/dfe/documentos")).andExpect(status().isUnauthorized());
    }

    @Test
    void listagemFiltraPorSituacaoDaManifestacao() throws Exception {
        inserirDocumento();

        mvc.perform(get("/api/v1/dfe/documentos").param("empresaId", "1").param("situacaoManifestacao", "NAO_MANIFESTADA").with(gerente()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].chaveAcesso").value(CHAVE));
        mvc.perform(get("/api/v1/dfe/documentos").param("situacaoManifestacao", "CONFIRMADA").with(gerente()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conteudo.length()").value(0));
    }

    /** Simula a passagem da 1 hora, sem esperar. */
    private void liberarConsulta() {
        jdbc.update("UPDATE dfe_controle_nsu SET proxima_consulta_apos = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 MINUTE)");
    }

    private long inserirDocumento() {
        return inserirDocumento("HOMOLOGACAO");
    }

    private long inserirDocumento(String ambiente) {
        jdbc.update("""
                INSERT INTO dfe_documento_recebido (empresa_id, ambiente, chave_acesso, nsu, tipo_conteudo, nome_emitente,
                    situacao_manifestacao, data_criacao, data_atualizacao)
                VALUES (1, ?, ?, '000000000000001', 'RESUMO', 'FORNECEDOR FICTICIO LTDA', 'NAO_MANIFESTADA', NOW(6), NOW(6))
                """, ambiente, CHAVE);
        return jdbc.queryForObject("SELECT MAX(id) FROM dfe_documento_recebido", Long.class);
    }
}
