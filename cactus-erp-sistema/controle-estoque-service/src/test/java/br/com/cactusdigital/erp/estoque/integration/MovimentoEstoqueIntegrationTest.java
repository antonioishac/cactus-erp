package br.com.cactusdigital.erp.estoque.integration;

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

/** Ledger de estoque com MySQL real: custo médio ponderado, saldo insuficiente e saídas simultâneas (lock pessimista). */
@Testcontainers
@SpringBootTest
class MovimentoEstoqueIntegrationTest {

    private static final String URL = "/api/v1/movimentos";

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
    long depositoId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        depositoId = jdbc.queryForObject("SELECT id FROM deposito WHERE empresa_id = 1 ORDER BY id LIMIT 1", Long.class);
    }

    private static RequestPostProcessor movimentador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L)).authorities(new SimpleGrantedAuthority("ESTOQUE_MOVIMENTAR"));
    }

    private String movimento(long produtoId, String tipo, String quantidade, String custo) {
        return """
                {"produtoId":%d,"depositoId":%d,"tipoMovimento":"%s","quantidade":%s,"custoUnitario":%s,
                 "origemTipo":"AJUSTE_MANUAL"}
                """.formatted(produtoId, depositoId, tipo, quantidade, custo);
    }

    private int enviar(String corpo) throws Exception {
        return mvc.perform(post(URL).with(movimentador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andReturn().getResponse().getStatus();
    }

    private BigDecimal saldo(long produtoId, String coluna) {
        return jdbc.queryForObject("SELECT " + coluna + " FROM saldo_estoque WHERE produto_id = ? AND deposito_id = ?",
                BigDecimal.class, produtoId, depositoId);
    }

    @Test
    void entradasRecalculamOCustoMedioPonderado() throws Exception {
        assertThat(enviar(movimento(8001, "ENTRADA", "10", "5.00"))).isEqualTo(201);
        assertThat(enviar(movimento(8001, "ENTRADA", "10", "7.00"))).isEqualTo(201);

        assertThat(saldo(8001, "quantidade")).isEqualByComparingTo("20");
        assertThat(saldo(8001, "custo_medio_ponderado")).isEqualByComparingTo("6");
    }

    @Test
    void saidaMaiorQueOSaldoRetorna422SemAlterarOSaldo() throws Exception {
        assertThat(enviar(movimento(8002, "ENTRADA", "10", "5.00"))).isEqualTo(201);

        assertThat(enviar(movimento(8002, "SAIDA", "11", "0"))).isEqualTo(422);
        assertThat(saldo(8002, "quantidade")).isEqualByComparingTo("10");

        assertThat(enviar(movimento(8002, "SAIDA", "4", "0"))).isEqualTo(201);
        assertThat(saldo(8002, "quantidade")).isEqualByComparingTo("6");
        // Saída não altera o custo médio.
        assertThat(saldo(8002, "custo_medio_ponderado")).isEqualByComparingTo("5");
    }

    @Test
    void saidasSimultaneasNuncaDeixamOSaldoNegativo() throws Exception {
        assertThat(enviar(movimento(8003, "ENTRADA", "10", "2.00"))).isEqualTo(201);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return enviar(movimento(8003, "SAIDA", "3", "0"));
            }));
        }
        largada.countDown();
        int aceitas = 0;
        int rejeitadas = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 201) {
                aceitas++;
            } else if (codigo == 422) {
                rejeitadas++;
            }
        }
        pool.shutdown();

        // 10 unidades, saídas de 3: cabem exatamente 3; as outras 5 são rejeitadas por saldo insuficiente.
        assertThat(aceitas).isEqualTo(3);
        assertThat(rejeitadas).isEqualTo(5);
        assertThat(saldo(8003, "quantidade")).isEqualByComparingTo("1");
    }

    @Test
    void primeirasEntradasSimultaneasDeUmProdutoNovoSomamTodas() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return enviar(movimento(8005, "ENTRADA", "2", "3.00"));
            }));
        }
        largada.countDown();
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(201);
        }
        pool.shutdown();
        assertThat(saldo(8005, "quantidade")).isEqualByComparingTo("16");
    }

    @Test
    void semAuthorityRetorna403() throws Exception {
        int codigo = mvc.perform(post(URL).with(jwt().jwt(j -> j.claim("usuarioId", 1L)))
                        .contentType(MediaType.APPLICATION_JSON).content(movimento(8004, "ENTRADA", "1", "1")))
                .andExpect(status().isForbidden()).andReturn().getResponse().getStatus();
        assertThat(codigo).isEqualTo(403);
    }
}
