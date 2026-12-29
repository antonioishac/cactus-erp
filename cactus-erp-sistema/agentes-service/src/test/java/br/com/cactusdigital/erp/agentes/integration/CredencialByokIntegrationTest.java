package br.com.cactusdigital.erp.agentes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.agentes.byok.FabricaModeloByok;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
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
 * Chave própria de IA (BYOK) contra MySQL real, com o provedor falso (nenhuma chamada de rede): a chave só existe
 * cifrada, nunca volta na API, SSRF recusado, isolamento por empresa, teste de conexão, e o roteador usa a credencial
 * ativa da empresa (e só dela) contabilizando os tokens.
 */
@Testcontainers
@SpringBootTest(properties = {"cactus.agentes.byok.habilitado=true",
        "cactus.agentes.byok.chave-mestra=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="})
class CredencialByokIntegrationTest {

    private static final String SEGREDO = "sk-ant-api03-SEGREDO-ABCD";

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @Autowired ModeloRouter roteador;

    @MockitoBean FabricaModeloByok fabrica;
    @MockitoBean br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient cadastro;
    @MockitoBean br.com.cactusdigital.erp.agentes.anomalia.BiClient bi;
    @MockitoBean br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient financeiro;
    @MockitoBean br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient estoque;

    MockMvc mvc;

    private static RequestPostProcessor usuario(long empresaId, String... autoridades) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", 7L).claim("login", "gerente.ana"))
                .authorities(Arrays.stream(autoridades).map(SimpleGrantedAuthority::new).toArray(GrantedAuthority[]::new));
    }

    private static RequestPostProcessor admin(long empresaId) {
        return usuario(empresaId, "AGENTES_CONSULTAR", "AGENTES_GERENCIAR");
    }

    private static String corpoAnthropic(String chave) {
        String c = chave == null ? "" : ",\"chave\":\"" + chave + "\"";
        return "{\"provedor\":\"ANTHROPIC\",\"modelo\":\"claude-sonnet-5-5\"" + c + "}";
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        reset(fabrica);
        jdbc.update("DELETE FROM agente_credencial");
        jdbc.update("DELETE FROM agente_empresa");
        jdbc.update("DELETE FROM agente_preco_modelo");
        jdbc.update("DELETE FROM agente_consumo_modelo");
    }

    private long cadastrar(long empresaId) throws Exception {
        var r = mvc.perform(post("/api/v1/agentes/credenciais").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content(corpoAnthropic(SEGREDO))).andExpect(status().isCreated()).andReturn();
        return ((Number) com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
    }

    @Test
    void chaveFicaCifradaNoBancoENuncaVoltaNaApi() throws Exception {
        var r = mvc.perform(post("/api/v1/agentes/credenciais").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                        .content(corpoAnthropic(SEGREDO)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chaveMascarada").value("****ABCD"))
                .andExpect(jsonPath("$.chave").doesNotExist())
                .andExpect(jsonPath("$.ativa").value(true))
                .andReturn();
        assertThat(r.getResponse().getContentAsString()).doesNotContain(SEGREDO);

        String guardado = jdbc.queryForObject("SELECT chave_cifrada FROM agente_credencial WHERE empresa_id = 1", String.class);
        assertThat(guardado).startsWith("v1:").doesNotContain("SEGREDO");
        assertThat(jdbc.queryForObject("SELECT chave_ultimos4 FROM agente_credencial WHERE empresa_id = 1", String.class)).isEqualTo("ABCD");

        String lista = mvc.perform(get("/api/v1/agentes/credenciais").with(admin(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.byokHabilitado").value(true))
                .andExpect(jsonPath("$.credenciais[0].chaveMascarada").value("****ABCD"))
                .andReturn().getResponse().getContentAsString();
        assertThat(lista).doesNotContain(SEGREDO).doesNotContain("v1:");
    }

    @Test
    void umaCredencialPorEmpresaEChaveObrigatoriaNaCriacao() throws Exception {
        cadastrar(1);
        mvc.perform(post("/api/v1/agentes/credenciais").with(admin(1)).contentType(MediaType.APPLICATION_JSON).content(corpoAnthropic(SEGREDO)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AGENTES_CREDENCIAL_JA_EXISTE"));
        mvc.perform(post("/api/v1/agentes/credenciais").with(admin(2)).contentType(MediaType.APPLICATION_JSON).content(corpoAnthropic(null)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("AGENTES_CHAVE_OBRIGATORIA"));
        mvc.perform(post("/api/v1/agentes/credenciais").with(admin(2)).contentType(MediaType.APPLICATION_JSON).content(corpoAnthropic("curta")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void trocarAChaveAtualizaOMascaradoEVazioMantem() throws Exception {
        long id = cadastrar(1);
        String cifradoAntes = jdbc.queryForObject("SELECT chave_cifrada FROM agente_credencial WHERE id = ?", String.class, id);

        mvc.perform(put("/api/v1/agentes/credenciais/{id}", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provedor\":\"ANTHROPIC\",\"modelo\":\"claude-opus-5-6\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modelo").value("claude-opus-5-6")).andExpect(jsonPath("$.chaveMascarada").value("****ABCD"));
        assertThat(jdbc.queryForObject("SELECT chave_cifrada FROM agente_credencial WHERE id = ?", String.class, id)).isEqualTo(cifradoAntes);

        mvc.perform(put("/api/v1/agentes/credenciais/{id}", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON).content(corpoAnthropic("sk-nova-chave-WXYZ")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chaveMascarada").value("****WXYZ"));
        assertThat(jdbc.queryForObject("SELECT chave_cifrada FROM agente_credencial WHERE id = ?", String.class, id)).isNotEqualTo(cifradoAntes);
    }

    @Test
    void urlDoProvedorOpenAiCompativelPassaPeloAntiSsrf() throws Exception {
        for (String url : List.of("http://8.8.8.8/v1", "https://127.0.0.1/v1", "https://10.0.0.5/v1", "https://169.254.169.254/latest", "https://localhost/v1",
                "https://8.8.8.8:8443/v1")) {
            mvc.perform(post("/api/v1/agentes/credenciais").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"provedor\":\"OPENAI_COMPATIVEL\",\"urlBase\":\"" + url + "\",\"modelo\":\"gpt-x\",\"chave\":\"" + SEGREDO + "\"}"))
                    .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_URL_PROVEDOR_INVALIDA"));
        }
        mvc.perform(post("/api/v1/agentes/credenciais").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provedor\":\"OPENAI_COMPATIVEL\",\"modelo\":\"gpt-x\",\"chave\":\"" + SEGREDO + "\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/agentes/credenciais").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provedor\":\"OPENAI_COMPATIVEL\",\"urlBase\":\"https://8.8.8.8/v1/\",\"modelo\":\"gpt-x\",\"chave\":\"" + SEGREDO + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.urlBase").value("https://8.8.8.8/v1"));
    }

    @Test
    void soAgentesGerenciarMexeNaChaveEUmaEmpresaNaoVeAOutra() throws Exception {
        long id = cadastrar(1);
        mvc.perform(get("/api/v1/agentes/credenciais").with(usuario(1, "AGENTES_CONSULTAR"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/agentes/credenciais").with(usuario(1, "AGENTES_CONSULTAR", "AGENTES_DECIDIR")).contentType(MediaType.APPLICATION_JSON)
                .content(corpoAnthropic(SEGREDO))).andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/agentes/credenciais").with(admin(2))).andExpect(status().isOk()).andExpect(jsonPath("$.credenciais").isEmpty());
        mvc.perform(put("/api/v1/agentes/credenciais/{id}", id).with(admin(2)).contentType(MediaType.APPLICATION_JSON).content(corpoAnthropic(SEGREDO)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/agentes/credenciais/{id}/testar", id).with(admin(2))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/agentes/credenciais/{id}", id).with(admin(2))).andExpect(status().isNotFound());
        verify(fabrica, never()).criar(any(), anyInt());

        mvc.perform(delete("/api/v1/agentes/credenciais/{id}", id).with(admin(1))).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM agente_credencial", Integer.class)).isZero();
    }

    @Test
    void testarConexaoUsaChamadaMinimaERegistraOResultadoSemVazarDetalhes() throws Exception {
        long id = cadastrar(1);
        ModeloLinguagem ok = modelo(1, 1);
        when(fabrica.criar(any(), anyInt())).thenReturn(ok);
        mvc.perform(post("/api/v1/agentes/credenciais/{id}/testar", id).with(admin(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        assertThat(jdbc.queryForObject("SELECT ultimo_teste_ok FROM agente_credencial WHERE id = ?", Boolean.class, id)).isTrue();

        when(fabrica.criar(any(), anyInt())).thenThrow(new IllegalStateException("401 invalid x-api-key " + SEGREDO));
        var r = mvc.perform(post("/api/v1/agentes/credenciais/{id}/testar", id).with(admin(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false)).andReturn();
        assertThat(r.getResponse().getContentAsString()).doesNotContain(SEGREDO).doesNotContain("401");
        assertThat(jdbc.queryForObject("SELECT ultimo_teste_ok FROM agente_credencial WHERE id = ?", Boolean.class, id)).isFalse();
    }

    @Test
    void roteadorUsaACredencialAtivaDaEmpresaEContabilizaOsTokens() throws Exception {
        long id = cadastrar(1);
        when(fabrica.criar(any())).thenReturn(modelo(100, 40));

        ModeloLinguagem m = roteador.para(1L, PerfilModelo.NUVEM);
        m.responder("s", "u");
        m.responder("s", "u");

        var linha = jdbc.queryForMap("SELECT tokens_entrada_mes e, tokens_saida_mes s, mes_referencia m FROM agente_credencial WHERE id = ?", id);
        assertThat(((Number) linha.get("e")).longValue()).isEqualTo(200);
        assertThat(((Number) linha.get("s")).longValue()).isEqualTo(80);
        assertThat(linha.get("m")).isEqualTo(YearMonth.now(ZoneOffset.UTC).toString());
        mvc.perform(get("/api/v1/agentes/credenciais").with(admin(1)))
                .andExpect(jsonPath("$.credenciais[0].tokensEntradaMes").value(200)).andExpect(jsonPath("$.credenciais[0].tokensSaidaMes").value(80));

        // mês novo zera sozinho
        jdbc.update("UPDATE agente_credencial SET mes_referencia = '2020-01' WHERE id = ?", id);
        mvc.perform(get("/api/v1/agentes/credenciais").with(admin(1))).andExpect(jsonPath("$.credenciais[0].tokensEntradaMes").value(0));
        roteador.para(1L, PerfilModelo.NUVEM).responder("s", "u");
        assertThat(jdbc.queryForObject("SELECT tokens_entrada_mes FROM agente_credencial WHERE id = ?", Long.class, id)).isEqualTo(100);
    }

    @Test
    void semCredencialAtivaOuComPerfilLocalOPadraoValeENuncaAChaveDaEmpresa() throws Exception {
        long id = cadastrar(1);
        // outra empresa: sem credencial, o perfil NUVEM cai no padrão do ambiente (sem chave => indisponível)
        assertThatThrownBy(() -> roteador.para(2L, PerfilModelo.NUVEM)).isInstanceOf(BusinessException.class);
        // credencial desativada: idem
        mvc.perform(put("/api/v1/agentes/credenciais/{id}", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"provedor\":\"ANTHROPIC\",\"modelo\":\"claude-sonnet-5-5\",\"ativa\":false}")).andExpect(status().isOk());
        assertThatThrownBy(() -> roteador.para(1L, PerfilModelo.NUVEM)).isInstanceOf(BusinessException.class);
        // perfil LOCAL nunca usa a credencial de nuvem
        mvc.perform(put("/api/v1/agentes/credenciais/{id}", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"provedor\":\"ANTHROPIC\",\"modelo\":\"claude-sonnet-5-5\",\"ativa\":true}")).andExpect(status().isOk());
        try {
            roteador.para(1L, PerfilModelo.LOCAL);
        } catch (RuntimeException semOllama) {
            // sem Ollama no teste: tudo bem, o que importa é não ter ido à credencial
        }
        verify(fabrica, never()).criar(any());
        verify(fabrica, never()).criar(any(), anyInt());
    }

    @Test
    void credencialAtivaTornaNuvemDisponivelNaConfiguracaoDaEmpresa() throws Exception {
        mvc.perform(get("/api/v1/agentes/empresa").with(admin(1))).andExpect(jsonPath("$.modeloNuvemDisponivel").value(false));
        cadastrar(1);
        mvc.perform(get("/api/v1/agentes/empresa").with(admin(1))).andExpect(jsonPath("$.modeloNuvemDisponivel").value(true));
    }

    @Test
    void custoSoApareceDepoisDoPrecoCadastradoEFicaNaEmpresa() throws Exception {
        cadastrar(1);
        when(fabrica.criar(any())).thenReturn(modelo(1_000_000, 500_000));
        roteador.para(1L, PerfilModelo.NUVEM).responder("s", "u");

        mvc.perform(get("/api/v1/agentes/credenciais/custos").with(admin(1)))
                .andExpect(jsonPath("$.precos").isEmpty()).andExpect(jsonPath("$.haModeloSemPreco").value(true))
                .andExpect(jsonPath("$.consumo[0].tokensEntrada").value(1_000_000));
        mvc.perform(put("/api/v1/agentes/credenciais/precos").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"modelo\":\"claude-sonnet-5-5\",\"precoEntradaMilhao\":10,\"precoSaidaMilhao\":40}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.custoTotal").value(30.0))
                .andExpect(jsonPath("$.haModeloSemPreco").value(false));
        mvc.perform(get("/api/v1/agentes/credenciais/custos").with(admin(2)))
                .andExpect(jsonPath("$.precos").isEmpty()).andExpect(jsonPath("$.consumo").isEmpty());
    }

    private static ModeloLinguagem modelo(long entrada, long saida) {
        return new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.NUVEM; }
            @Override public RespostaModelo responder(String s, String u) { return new RespostaModelo("ok", entrada, saida); }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { return new RespostaModelo("ok", entrada, saida); }
        };
    }
}
