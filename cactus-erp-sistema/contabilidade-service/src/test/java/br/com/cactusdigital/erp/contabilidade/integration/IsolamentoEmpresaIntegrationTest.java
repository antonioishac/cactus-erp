package br.com.cactusdigital.erp.contabilidade.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import org.springframework.jdbc.core.JdbcTemplate;

/** Usuário da empresa 1 não acessa a empresa 2. */
@Testcontainers
@SpringBootTest
class IsolamentoEmpresaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    MockMvc mvc;

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor usuarioDaEmpresa1() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("CONTABIL_CONSULTAR"));
    }

    @Test
    void outraEmpresaNegada() throws Exception {
        mvc.perform(get("/api/v1/centros-custo/todos").param("empresaId", "2").with(usuarioDaEmpresa1())).andExpect(status().isForbidden());
        int propria = mvc.perform(get("/api/v1/centros-custo/todos").param("empresaId", "1").with(usuarioDaEmpresa1()))
                .andReturn().getResponse().getStatus();
        assertThat(propria).isNotEqualTo(403);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void orcamentoEComparadoEGravadoUmaVez() throws Exception {
        jdbc.update("insert into plano_conta (empresa_id, codigo, nome, tipo, natureza, conta_analitica, situacao, "
                + "data_criacao, data_atualizacao) values (1, '9.9', 'Teste', 'DESPESA', 'DEVEDORA', 1, 'A', now(), now())");
        Long conta = jdbc.queryForObject("select id from plano_conta where empresa_id = 1 and codigo = '9.9'", Long.class);
        var gerente = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(
                new SimpleGrantedAuthority("CONTABIL_GERENCIAR"), new SimpleGrantedAuthority("CONTABIL_CONSULTAR"));
        for (int valor : new int[] {100, 150}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/orcamentos")
                    .contentType("application/json").with(gerente)
                    .content("{\"empresaId\":1,\"competencia\":\"2026-03\",\"contaId\":" + conta + ",\"valor\":" + valor + "}"))
                    .andExpect(status().isNoContent());
        }
        String corpo = mvc.perform(get("/api/v1/orcamentos/comparativo").param("empresaId", "1")
                        .param("mesInicio", "2026-03").param("mesFim", "2026-03").with(gerente))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(corpo).contains("\"orcado\":150");
        mvc.perform(get("/api/v1/relatorios/dre/pdf").param("empresaId", "1")
                .param("dataInicio", "2026-03-01").param("dataFim", "2026-03-31").with(gerente))
                .andExpect(status().isOk());
    }

    @Test
    void registroDeOutraEmpresaNaoEEncontradoPorId() throws Exception {
        jdbc.update("insert into centro_custo (empresa_id, codigo, nome, situacao, data_criacao, data_atualizacao) "
                + "values (2, 'X', 'Alheio', 'A', now(), now())");
        Long id = jdbc.queryForObject("select id from centro_custo where empresa_id = 2", Long.class);

        mvc.perform(get("/api/v1/centros-custo/" + id).with(usuarioDaEmpresa1())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/centros-custo/" + id).with(jwt()
                .authorities(new SimpleGrantedAuthority("CONTABIL_CONSULTAR")))).andExpect(status().isOk());
    }

    @Test
    void planoPadraoAplicaSemAlterarOExistenteEEBloqueadoEmOutraEmpresa() throws Exception {
        var gerente = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("CONTABIL_GERENCIAR"));
        String url = "/api/v1/plano-contas/aplicar-padrao";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .param("empresaId", "2").with(gerente)).andExpect(status().isForbidden());
        // Empresa 1 tem o seed de demonstração: nada dele é alterado, o resto é criado e reaplicar não duplica.
        for (int i = 0; i < 2; i++) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                    .param("empresaId", "1").with(gerente)).andExpect(status().isOk());
        }
        assertThat(jdbc.queryForObject("select nome from plano_conta where empresa_id = 1 and codigo = '4.1'", String.class))
                .isEqualTo("Receita de Vendas");
        assertThat(jdbc.queryForObject("select count(*) from plano_conta where empresa_id = 1 and codigo = '1.1.2.01'",
                Integer.class)).isOne();
    }
}
