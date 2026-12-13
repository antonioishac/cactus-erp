package br.com.cactusdigital.erp.financeiro.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

/** Recebíveis de cartão do PDV com MySQL real: UNIQUE de idempotência, centavos na última parcela, concorrência e estorno. */
@Testcontainers
@SpringBootTest
class RecebivelCartaoIntegrationTest {

    private static final String URL = "/api/v1/pdv/vendas/recebiveis";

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

    private static RequestPostProcessor lancador() {
        return jwt().authorities(new SimpleGrantedAuthority("FINANCEIRO_LANCAR"));
    }

    private static String venda(long registroId, String valor, int parcelas) {
        return """
                {"registroId":%d,"empresaId":1,"pdvDispositivoId":"PDV-IT","dataVenda":"2026-12-01",
                 "pagamentos":[{"ordem":1,"codigoPagamentoNfce":"03","valor":%s,"tefTransacaoId":"TEF-%d",
                 "bandeira":"VISA","parcelas":%d}]}
                """.formatted(registroId, valor, registroId, parcelas);
    }

    private int contar(long registroId, String situacao) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM recebivel_cartao WHERE venda_registro_id = ? AND situacao = ?",
                Integer.class, registroId, situacao);
    }

    @Test
    void creditoParceladoGeraUmaParcelaPorMesComCentavosNaUltima() throws Exception {
        mvc.perform(post(URL).with(lancador()).contentType(MediaType.APPLICATION_JSON).content(venda(7001, "100.01", 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geradas").value(3));

        assertThat(contar(7001, "A_RECEBER")).isEqualTo(3);
        BigDecimal soma = jdbc.queryForObject(
                "SELECT SUM(valor_bruto) FROM recebivel_cartao WHERE venda_registro_id = 7001", BigDecimal.class);
        assertThat(soma).isEqualByComparingTo("100.01");
        BigDecimal ultima = jdbc.queryForObject(
                "SELECT valor_bruto FROM recebivel_cartao WHERE venda_registro_id = 7001 AND parcela = 3", BigDecimal.class);
        assertThat(ultima).isEqualByComparingTo("33.33");
    }

    @Test
    void repetirAChamadaNaoDuplica() throws Exception {
        String corpo = venda(7002, "60.00", 2);
        mvc.perform(post(URL).with(lancador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(jsonPath("$.geradas").value(2));
        mvc.perform(post(URL).with(lancador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geradas").value(0))
                .andExpect(jsonPath("$.jaExistentes").value(2));
        assertThat(contar(7002, "A_RECEBER")).isEqualTo(2);
    }

    @Test
    void entregasSimultaneasDaMesmaVendaRespondemOkSemDuplicar() throws Exception {
        String corpo = venda(7003, "90.00", 3);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post(URL).with(lancador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                        .andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(200);
        }
        pool.shutdown();
        assertThat(contar(7003, "A_RECEBER")).isEqualTo(3);
    }

    @Test
    void estornoCancelaUmaVezSomente() throws Exception {
        mvc.perform(post(URL).with(lancador()).contentType(MediaType.APPLICATION_JSON).content(venda(7004, "50.00", 2)))
                .andExpect(status().isOk());
        String estorno = "{\"vendaRegistroId\":7004,\"registroCancelamentoId\":7999,\"empresaId\":1}";
        mvc.perform(post(URL + "/estorno").with(lancador()).contentType(MediaType.APPLICATION_JSON).content(estorno))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cancelados").value(2));
        mvc.perform(post(URL + "/estorno").with(lancador()).contentType(MediaType.APPLICATION_JSON).content(estorno))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cancelados").value(0));
        assertThat(contar(7004, "CANCELADO")).isEqualTo(2);
    }

    @Test
    void semAuthorityRetorna403() throws Exception {
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(venda(7005, "10.00", 1)))
                .andExpect(status().isForbidden());
    }
}
