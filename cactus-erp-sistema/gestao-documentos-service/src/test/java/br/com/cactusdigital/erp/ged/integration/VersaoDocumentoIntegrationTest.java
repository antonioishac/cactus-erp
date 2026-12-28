package br.com.cactusdigital.erp.ged.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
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

/** Versões enviadas ao mesmo tempo entram todas, em sequência; documento excluído não recebe versão. */
@Testcontainers
@SpringBootTest(properties = "cactus.ged.storage.base-path=target/ged-teste")
class VersaoDocumentoIntegrationTest {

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

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor usuario() {
        return jwt().jwt(t -> t.claim("usuarioId", 1L))
                .authorities(new SimpleGrantedAuthority("GED_GERENCIAR"), new SimpleGrantedAuthority("GED_CONSULTAR"));
    }

    private static MockMultipartFile arquivo() {
        return new MockMultipartFile("arquivo", "contrato.txt", "text/plain", "conteudo".getBytes());
    }

    @Test
    void listaSemFiltroTrazAnexadosEFiltraPorTermoEVencimento() throws Exception {
        long vencido = criarDocumento("Alvara antigo");
        long anexado = criarDocumento("Alvara anexado");
        jdbc.update("UPDATE documento SET data_fim_vigencia = '2020-01-01' WHERE id = ?", vencido);
        jdbc.update("UPDATE documento SET entidade_tipo = 'PRODUTO', entidade_id = 1 WHERE id = ?", anexado);

        mvc.perform(get("/api/v1/documentos").param("termo", "alvara").with(usuario()))
                .andExpect(jsonPath("$.totalRegistros").value(2));
        mvc.perform(get("/api/v1/documentos").param("termo", "alvara").param("vencimentoAte", "2021-01-01").with(usuario()))
                .andExpect(jsonPath("$.totalRegistros").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(vencido));
    }

    @Test
    void versoesSimultaneasSaoNumeradasEmSequencia() throws Exception {
        long id = criarDocumento("Sequencia");
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return enviarVersao(id);
            }));
        }
        largada.countDown();
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(201);
        }
        pool.shutdown();
        assertThat(jdbc.queryForList(
                "SELECT numero_versao FROM documento_versao WHERE documento_id = ? ORDER BY numero_versao", Integer.class, id))
                .containsExactly(1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void documentoExcluidoNaoRecebeNovaVersao() throws Exception {
        long id = criarDocumento("Excluido");
        mvc.perform(delete("/api/v1/documentos/" + id).with(usuario())).andExpect(status().is2xxSuccessful());
        assertThat(enviarVersao(id)).isEqualTo(409);
    }

    @Test
    void cadaEmpresaSoVeOsProprios_eLegadoSoParaGerente() throws Exception {
        long legado = criarDocumento("Isolado legado");
        long daEmpresa1 = criarDocumento("Isolado um", daEmpresa(1L, "GED_GERENCIAR", "GED_CONSULTAR"));
        var outra = daEmpresa(2L, "GED_GERENCIAR", "GED_CONSULTAR");
        var consulta = daEmpresa(1L, "GED_CONSULTAR");

        for (String caminho : new String[] {"", "/versoes", "/conteudo"}) {
            mvc.perform(get("/api/v1/documentos/" + daEmpresa1 + caminho).with(outra)).andExpect(status().isNotFound());
        }
        mvc.perform(delete("/api/v1/documentos/" + daEmpresa1).with(outra)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documentos").param("termo", "Isolado").with(outra))
                .andExpect(jsonPath("$.totalRegistros").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(legado));
        mvc.perform(get("/api/v1/documentos").param("termo", "Isolado").with(consulta))
                .andExpect(jsonPath("$.totalRegistros").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(daEmpresa1));
        mvc.perform(get("/api/v1/documentos/" + legado + "/conteudo").with(consulta)).andExpect(status().isNotFound());

        long tipo = jdbc.queryForObject("SELECT tipo_documento_id FROM documento WHERE id = ?", Long.class, daEmpresa1);
        mvc.perform(put("/api/v1/documentos/" + daEmpresa1).with(daEmpresa(1L, "GED_GERENCIAR"))
                        .contentType("application/json")
                        .content("{\"tipoDocumentoId\":%d,\"nome\":\"Renomeado\",\"dataFimVigencia\":\"2030-01-01\"}".formatted(tipo)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Renomeado"));
    }

    private static RequestPostProcessor daEmpresa(long empresaId, String... permissoes) {
        return jwt().jwt(t -> t.claim("usuarioId", 1L).claim("empresaId", empresaId))
                .authorities(java.util.Arrays.stream(permissoes).map(SimpleGrantedAuthority::new)
                        .toArray(SimpleGrantedAuthority[]::new));
    }

    private int enviarVersao(long id) throws Exception {
        return mvc.perform(multipart("/api/v1/documentos/" + id + "/versoes").file(arquivo()).with(usuario()))
                .andReturn().getResponse().getStatus();
    }

    private long criarDocumento(String nome) throws Exception {
        return criarDocumento(nome, usuario());
    }

    private long criarDocumento(String nome, RequestPostProcessor quem) throws Exception {
        jdbc.update("INSERT INTO tipo_documento (nome, tamanho_maximo_mb, situacao, data_criacao, data_atualizacao) VALUES (?,1,'A',NOW(6),NOW(6))", nome);
        long tipo = jdbc.queryForObject("SELECT MAX(id) FROM tipo_documento", Long.class);
        MockMultipartFile metadados = new MockMultipartFile("metadados", "", "application/json",
                "{\"tipoDocumentoId\":%d,\"nome\":\"%s\"}".formatted(tipo, nome).getBytes());
        String criado = mvc.perform(multipart("/api/v1/documentos").file(metadados).file(arquivo()).with(quem))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criado);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }
}
