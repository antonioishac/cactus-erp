package br.com.cactusdigital.erp.seguranca.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Usuários com MySQL real: migrations V1+ e seeds, hash da senha, login único, validação e RBAC. */
@Testcontainers
@SpringBootTest
class UsuarioIntegrationTest {

    private static final String URL = "/api/v1/usuarios";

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
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired br.com.cactusdigital.erp.seguranca.service.TokenClaimsService tokenClaimsService;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor gerente() {
        return jwt().authorities(new SimpleGrantedAuthority("SEGURANCA_GERENCIAR"));
    }

    private static String usuario(String login, String senha) {
        return "{\"login\":\"%s\",\"senha\":\"%s\",\"nome\":\"Teste IT\",\"ativo\":true}".formatted(login, senha);
    }

    @Test
    void criaUsuarioGravandoSomenteOHashDaSenha() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.hash", "Senha@12345")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.login").value("it.hash"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());

        String hash = jdbc.queryForObject("SELECT senha_hash FROM usuario WHERE login = 'it.hash'", String.class);
        assertThat(hash).isNotEqualTo("Senha@12345");
        assertThat(passwordEncoder.matches("Senha@12345", hash)).isTrue();
        assertThat(passwordEncoder.matches("outra-senha", hash)).isFalse();
    }

    @Test
    void loginDuplicadoRetorna409() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.dup", "Senha@12345")))
                .andExpect(status().isCreated());
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.dup", "Senha@12345")))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE login = 'it.dup'", Integer.class)).isEqualTo(1);
    }

    @Test
    void senhaCurtaRetorna400() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.curta", "123")))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE login = 'it.curta'", Integer.class)).isZero();
    }

    @Test
    void semAuthorityRetorna403() throws Exception {
        mvc.perform(post(URL).with(jwt().authorities(new SimpleGrantedAuthority("SEGURANCA_CONSULTAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(usuario("it.proibido", "Senha@12345")))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE login = 'it.proibido'", Integer.class)).isZero();
    }

    @Test
    void lojistaRecebeSomenteOEscopoDaLojaMesmoComPapelAtribuido() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"it.lojista\",\"senha\":\"Senha@12345\",\"nome\":\"Lojista\",\"ativo\":true,\"lojaId\":7}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lojaId").value(7));
        // Mesmo que alguém atribua um papel amplo, o token do lojista não ganha nada além da loja.
        jdbc.update("""
                INSERT INTO usuario_papel_empresa (usuario_id, papel_id, empresa_id, data_criacao, data_atualizacao)
                SELECT u.id, p.id, 1, NOW(6), NOW(6) FROM usuario u JOIN papel p ON p.nome = 'ADMIN' WHERE u.login = 'it.lojista'
                """);

        var claims = tokenClaimsService.resolverEmpresaPadrao("it.lojista");

        assertThat(claims.lojaId()).isEqualTo(7L);
        assertThat(claims.empresaId()).isNull();
        assertThat(claims.authorities()).containsExactlyInAnyOrder("LOJA_CONSULTAR", "LOJA_GERENCIAR");
    }

    @Test
    void usuarioInternoNaoTemLojaNoToken() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.interno", "Senha@12345")))
                .andExpect(status().isCreated());

        assertThat(tokenClaimsService.resolverEmpresaPadrao("it.interno").lojaId()).isNull();
    }

    /** Regressão: lojista não tem empresa e o dev-login respondia 500 ao gravar o claim nulo. */
    @Test
    void lojistaSemEmpresaConsegueEntrar() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"it.entra\",\"senha\":\"Senha@12345\",\"nome\":\"Lojista\",\"ativo\":true,\"lojaId\":3}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"it.entra\",\"senha\":\"Senha@12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void usuarioTrocaAPropriaSenhaSoComASenhaAtual() throws Exception {
        mvc.perform(post(URL).with(gerente()).contentType(MediaType.APPLICATION_JSON).content(usuario("it.minha", "Senha@12345")))
                .andExpect(status().isCreated());
        var eu = jwt().jwt(j -> j.claim("login", "it.minha"));
        String url = "/api/v1/auth/minha-senha";
        String errada = "{\"senhaAtual\":\"errada-123\",\"novaSenha\":\"NovaSenha@1\"}";
        String igual = "{\"senhaAtual\":\"Senha@12345\",\"novaSenha\":\"Senha@12345\"}";
        String certa = "{\"senhaAtual\":\"Senha@12345\",\"novaSenha\":\"NovaSenha@1\"}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/auth/me").with(eu))
                .andExpect(jsonPath("$.senhaProvisoria").value(true));
        mvc.perform(post(url).with(eu).contentType(MediaType.APPLICATION_JSON).content(errada)).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(url).with(eu).contentType(MediaType.APPLICATION_JSON).content(igual)).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(url).with(eu).contentType(MediaType.APPLICATION_JSON).content(certa)).andExpect(status().isNoContent());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/auth/me").with(eu))
                .andExpect(jsonPath("$.senhaProvisoria").value(false));
        String hash = jdbc.queryForObject("SELECT senha_hash FROM usuario WHERE login = 'it.minha'", String.class);
        assertThat(passwordEncoder.matches("NovaSenha@1", hash)).isTrue();
        assertThat(passwordEncoder.matches("Senha@12345", hash)).isFalse();
    }
}
