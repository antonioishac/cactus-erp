package br.com.cactusdigital.erp.os.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Ações simultâneas na OS: aprovação e encerramento únicos, e total que não perde item (lock na OS). */
@Testcontainers
@SpringBootTest
class AprovarOrcamentoOsIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    br.com.cactusdigital.erp.os.client.ProdutoCadastroClient produtos;
    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor operador() {
        return jwt().authorities(new SimpleGrantedAuthority("OS_ABRIR"), new SimpleGrantedAuthority("OS_CONSULTAR"));
    }

    @Test
    void usuarioDeOutraEmpresaNaoEnxergaAOs() throws Exception {
        long osId = criarOs();
        jdbc.update("UPDATE os_abertura SET empresa_id = 2 WHERE id = ?", osId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/os-aberturas/" + osId)
                        .with(jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                                .authorities(new SimpleGrantedAuthority("OS_CONSULTAR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void listagemFiltraAtrasadasEEncerradas() throws Exception {
        long osId = criarOs();
        jdbc.update("UPDATE os_abertura SET data_previsao = '2000-01-01' WHERE id = ?", osId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/os-aberturas?atrasadas=true&abertas=true&size=200").with(operador()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.conteudo[?(@.id == " + osId + ")]").isNotEmpty());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/os-aberturas?abertas=false&size=200").with(operador()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.conteudo[?(@.id == " + osId + ")]").isEmpty());
    }

    @Test
    void aprovacoesSimultaneasDoOrcamentoAceitamApenasUma() throws Exception {
        long osId = criarOs();
        List<Integer> codigos = emParalelo(6, i -> post("/api/v1/os-aberturas/" + osId + "/aprovar-orcamento"));
        assertThat(codigos).filteredOn(c -> c == 200).as("aprovações aceitas").hasSize(1);
        assertThat(codigos).filteredOn(c -> c != 200).containsOnly(409);
    }

    @Test
    void itensLancadosAoMesmoTempoEntramTodosNoTotalDaOs() throws Exception {
        long osId = criarOs();
        List<Integer> codigos = emParalelo(6, i -> item(osId));
        assertThat(codigos).containsOnly(201);
        assertThat(total(osId)).isEqualByComparingTo("60");
    }

    @Test
    void osEncerradaNaoAceitaItemNemNovoEncerramento() throws Exception {
        long osId = criarOs();
        List<Integer> codigos = emParalelo(6, i -> post("/api/v1/os-aberturas/" + osId + "/encerrar"));
        assertThat(codigos).filteredOn(c -> c == 200).as("encerramentos aceitos").hasSize(1);
        assertThat(codigos).filteredOn(c -> c != 200).containsOnly(409);

        mvc.perform(item(osId).with(operador())).andExpect(status().isConflict());
        assertThat(total(osId)).isEqualByComparingTo("0");
    }

    @Test
    void reaberturaExigeGerenciaVoltaAAceitarItemERegistraOMotivo() throws Exception {
        long osId = criarOs();
        MockHttpServletRequestBuilder reabrir = post("/api/v1/os-aberturas/" + osId + "/reabrir")
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"faltou uma peça\"}");
        RequestPostProcessor gerente = jwt().authorities(new SimpleGrantedAuthority("OS_GERENCIAR"));

        mvc.perform(reabrir.with(gerente)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/os-aberturas/" + osId + "/encerrar").with(operador())).andExpect(status().isOk());
        mvc.perform(reabrir.with(operador())).andExpect(status().isForbidden());
        mvc.perform(reabrir.with(gerente)).andExpect(status().isOk());

        mvc.perform(item(osId).with(operador())).andExpect(status().isCreated());
        assertThat(jdbc.queryForList("SELECT observacao FROM os_evolucao WHERE os_abertura_id = ?", String.class, osId))
                .containsExactly("OS reaberta: faltou uma peça");
    }

    @Test
    void contratoVencidoAbreUmaOsSoEAvancaAData() throws Exception {
        criarOs();
        long status = jdbc.queryForObject("SELECT MAX(id) FROM os_status", Long.class);
        RequestPostProcessor gerente = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 7L))
                .authorities(new SimpleGrantedAuthority("OS_GERENCIAR"));
        mvc.perform(post("/api/v1/os-contratos").with(gerente).contentType(MediaType.APPLICATION_JSON).content(
                        ("{\"empresaId\":7,\"clienteId\":1,\"osStatusId\":%d,\"descricao\":\"Preventiva\",\"valor\":150,"
                                + "\"intervaloMeses\":1,\"proximaData\":\"2000-01-01\",\"ativo\":true}").formatted(status)))
                .andExpect(status().isCreated());
        for (int esperadas : new int[] {1, 0}) {
            mvc.perform(post("/api/v1/os-contratos/gerar-vencidas").with(gerente)).andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath("$.geradas").value(esperadas));
        }
        assertThat(jdbc.queryForObject("SELECT SUM(valor_total) FROM os_abertura WHERE empresa_id = 7", BigDecimal.class))
                .isEqualByComparingTo("150");
        assertThat(jdbc.queryForObject("SELECT proxima_data > CURRENT_DATE FROM os_contrato", Boolean.class)).isTrue();
    }

    private long criarOs() throws Exception {
        String codigo = "S" + System.nanoTime() % 1_000_000;
        jdbc.update("INSERT INTO os_status (codigo, nome, situacao, data_criacao, data_atualizacao) VALUES (?,'Aberta','A',NOW(6),NOW(6))",
                codigo.substring(0, 2));
        long statusId = jdbc.queryForObject("SELECT MAX(id) FROM os_status", Long.class);
        String criada = mvc.perform(post("/api/v1/os-aberturas").with(operador()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"osStatusId\":%d,\"empresaId\":1,\"clienteId\":1}".formatted(statusId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criada);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    private static MockHttpServletRequestBuilder item(long osId) {
        return post("/api/v1/os-aberturas/" + osId + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"SERVICO\",\"quantidade\":1,\"valorUnitario\":10}");
    }

    private BigDecimal total(long osId) {
        return jdbc.queryForObject("SELECT valor_total FROM os_abertura WHERE id = ?", BigDecimal.class, osId);
    }

    private List<Integer> emParalelo(int threads, IntFunction<MockHttpServletRequestBuilder> requisicao) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int indice = i;
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(requisicao.apply(indice).with(operador())).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        List<Integer> codigos = new ArrayList<>();
        for (Future<Integer> r : respostas) {
            codigos.add(r.get());
        }
        pool.shutdown();
        return codigos;
    }

    @Test
    void pecaInativaOuExcluidaNaoEntraNaOs() throws Exception {
        long osId = criarOs();
        org.mockito.Mockito.doThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO))
                .when(produtos).exigirAtivo(5L);

        mvc.perform(post("/api/v1/os-aberturas/" + osId + "/itens").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"PRODUTO\",\"produtoId\":5,\"quantidade\":1,\"valorUnitario\":10}"))
                .andExpect(status().is(422));
        assertThat(total(osId)).isEqualByComparingTo("0");
    }
}
