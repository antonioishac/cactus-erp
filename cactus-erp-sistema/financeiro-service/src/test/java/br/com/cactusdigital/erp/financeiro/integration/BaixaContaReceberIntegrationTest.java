package br.com.cactusdigital.erp.financeiro.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** Baixa de título a receber com MySQL real: título quitado não pode receber baixas simultâneas a mais. */
@Testcontainers
@SpringBootTest
class BaixaContaReceberIntegrationTest {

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

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("FINANCEIRO_LANCAR"),
                new SimpleGrantedAuthority("FINANCEIRO_GERENCIAR"), new SimpleGrantedAuthority("CAIXA_GERENCIAR"),
                new SimpleGrantedAuthority("CAIXA_MOVIMENTAR"));
    }

    private long criar(String url, String json) throws Exception {
        String resposta = mvc.perform(post(url).with(admin()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(resposta);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void baixasSimultaneasDoValorTotalAceitamApenasUma() throws Exception {
        long natureza = criar("/api/v1/naturezas-financeiras",
                "{\"empresaId\":1,\"codigo\":\"REC\",\"descricao\":\"Receita\",\"tipo\":\"RECEITA\"}");
        long tipoDoc = criar("/api/v1/tipos-documento-financeiro", "{\"codigo\":\"DUP\",\"descricao\":\"Duplicata\"}");
        long conta = criar("/api/v1/contas-bancarias",
                "{\"empresaId\":1,\"tipo\":\"CAIXA_INTERNO\",\"nome\":\"Caixa IT\",\"dataSaldoInicial\":\"2026-01-01\",\"saldoInicial\":0}");
        long titulo = criar("/api/v1/contas-receber", """
                {"empresaId":1,"clienteId":1,"naturezaFinanceiraId":%d,"tipoDocumentoId":%d,"contaBancariaId":%d,
                 "dataEmissao":"2026-12-01","dataVencimento":"2026-12-30","valorOriginal":100.00}
                """.formatted(natureza, tipoDoc, conta));

        String baixa = "{\"valorBaixa\":100.00,\"contaBancariaId\":%d,\"dataBaixa\":\"2026-12-02\"}".formatted(conta);
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/contas-receber/" + titulo + "/baixas").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(baixa)).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitas = 0;
        for (Future<Integer> r : respostas) {
            if (r.get() == 200) {
                aceitas++;
            }
        }
        pool.shutdown();

        Integer baixas = jdbc.queryForObject(
                "SELECT COUNT(*) FROM baixa_conta_receber WHERE conta_receber_id = ? AND estornado = 0", Integer.class, titulo);
        assertThat(aceitas).as("baixas aceitas").isEqualTo(1);
        assertThat(baixas).as("baixas gravadas").isEqualTo(1);
    }
}
