package br.com.cactusdigital.erp.loja.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Papel da equipe (loja_usuario) aplicado no painel: permitido/negado por papel; sem registro mantém o comportamento anterior. */
@Testcontainers
@SpringBootTest
class PapelEquipeLojaIntegrationTest {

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
    MockMvc mvc;
    long loja;

    private void membro(String email, String papel, String situacao) {
        jdbc.update("INSERT INTO loja_usuario (loja_id, nome, email, papel, situacao, data_criacao, data_atualizacao) VALUES (?, ?, ?, ?, ?, NOW(6), NOW(6))",
                loja, email, email, papel, situacao);
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Papel', ?, NOW(6), NOW(6))",
                "papel" + System.nanoTime());
        loja = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        membro("adm@x.com", "ADMINISTRADOR", "A");
        membro("op@x.com", "PEDIDOS", "A");
        membro("cat@x.com", "CATALOGO", "A");
        membro("mkt@x.com", "MARKETING", "A");
        membro("off@x.com", "ADMINISTRADOR", "I");
    }

    private RequestPostProcessor como(String login) {
        return jwt().jwt(j -> j.claim("lojaId", loja).claim("login", login)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    @Test
    void somenteAdministradorGerenciaEquipeETema() throws Exception {
        String tema = "/api/v1/lojas/" + loja + "/tema";
        mvc.perform(put("/api/v1/usuarios-loja/999999").with(como("op@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(tema).with(como("op@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(put(tema).with(como("mkt@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        // ADMINISTRADOR passa pela regra de papel (o resultado final vem da validação do corpo, não 403).
        int adm = mvc.perform(put(tema).with(como("adm@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus();
        org.assertj.core.api.Assertions.assertThat(adm).isNotEqualTo(403);
    }

    @Test
    void operadorVePedidosEEstoqueMasNaoCatalogoNemEquipe() throws Exception {
        mvc.perform(get("/api/v1/pedidos").with(como("op@x.com"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/lojas/" + loja + "/estoque").with(como("op@x.com"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categorias-loja").with(como("op@x.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuarios-loja").param("lojaId", String.valueOf(loja)).with(como("op@x.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuarios-loja").param("lojaId", String.valueOf(loja)).with(como("adm@x.com"))).andExpect(status().isOk());
    }

    @Test
    void cadaPapelEnxergaSuaArea() throws Exception {
        mvc.perform(get("/api/v1/categorias-loja").with(como("cat@x.com"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/pedidos").with(como("cat@x.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/avaliacoes").with(como("mkt@x.com"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/pedidos").with(como("mkt@x.com"))).andExpect(status().isForbidden());
    }

    @Test
    void membroInativoEhNegado() throws Exception {
        mvc.perform(get("/api/v1/pedidos").with(como("off@x.com"))).andExpect(status().isForbidden());
    }

    @Test
    void foraDaEquipeEhNegadoQuandoALojaTemEquipe() throws Exception {
        mvc.perform(get("/api/v1/pedidos").with(como("naoexiste@x.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/categorias-loja").with(como("naoexiste@x.com"))).andExpect(status().isForbidden());
        // staff (sem claim lojaId) não é afetado
        mvc.perform(get("/api/v1/pedidos").with(jwt().authorities(new SimpleGrantedAuthority("LOJA_CONSULTAR")))).andExpect(status().isOk());
    }

    @Test
    void lojaSemEquipeMantemComportamentoAnterior() throws Exception {
        jdbc.update("DELETE FROM loja_usuario WHERE loja_id = ?", loja);
        mvc.perform(get("/api/v1/pedidos").with(como("naoexiste@x.com"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categorias-loja").with(como("naoexiste@x.com"))).andExpect(status().isOk());
    }

    @Test
    void grafiaCodificadaDoCaminhoNaoContornaOPapel() throws Exception {
        String base = "/api/v1/lojas/" + loja + "/";
        // Usa URI pronta: com String o MockMvc recodifica o '%' (vira %25) e o firewall recusaria por motivo alheio ao teste.
        // %74ema = "tema" com 't' codificado: o servlet decodifica e a requisicao CHEGA ao interceptor -> deve ser 403.
        mvc.perform(put(java.net.URI.create(base + "%74ema")).with(como("op@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(java.net.URI.create(base + "%74%65ma")).with(como("mkt@x.com")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        // Grafias que o firewall HTTP pode recusar antes do interceptor (defesa em profundidade): 400 ou 403, nunca 2xx.
        for (String grafia : new String[] {"%2e/tema", "./tema", "x/../tema", ";x=1/tema", "%2ftema", "/tema", "%3Btema", "tema/"}) {
            int status = mvc.perform(put(java.net.URI.create(base + grafia)).with(como("op@x.com"))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andReturn().getResponse().getStatus();
            org.assertj.core.api.Assertions.assertThat(status).as("grafia %s", grafia).isIn(400, 403, 404);
        }
    }
}
