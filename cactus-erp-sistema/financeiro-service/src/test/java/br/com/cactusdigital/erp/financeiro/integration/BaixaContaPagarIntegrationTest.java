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

/** Baixa de título a pagar com MySQL real: título quitado não pode receber baixas simultâneas a mais. */
@Testcontainers
@SpringBootTest
class BaixaContaPagarIntegrationTest {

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

    private long novoTitulo(long conta, long natureza, long tipoDoc, String valor) throws Exception {
        return criar("/api/v1/contas-pagar", """
                {"empresaId":1,"fornecedorId":1,"naturezaFinanceiraId":%d,"tipoDocumentoId":%d,"contaBancariaId":%d,
                 "dataEmissao":"2026-12-01","dataVencimento":"2026-12-30","valorOriginal":%s}
                """.formatted(natureza, tipoDoc, conta, valor));
    }

    private int baixarEmParalelo(long titulo, long conta, String valor, int threads) throws Exception {
        String baixa = "{\"valorBaixa\":%s,\"contaBancariaId\":%d,\"dataBaixa\":\"2026-12-02\"}".formatted(valor, conta);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/contas-pagar/" + titulo + "/baixas").with(admin())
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
        return aceitas;
    }

    private long[] base() throws Exception {
        long natureza = criar("/api/v1/naturezas-financeiras",
                "{\"empresaId\":1,\"codigo\":\"R%d\",\"descricao\":\"Despesa\",\"tipo\":\"DESPESA\"}".formatted(System.nanoTime() % 100000));
        long tipoDoc = criar("/api/v1/tipos-documento-financeiro",
                "{\"codigo\":\"D%d\",\"descricao\":\"Duplicata\"}".formatted(System.nanoTime() % 100000));
        long conta = criar("/api/v1/contas-bancarias",
                "{\"empresaId\":1,\"tipo\":\"CAIXA_INTERNO\",\"nome\":\"Caixa IT\",\"dataSaldoInicial\":\"2026-01-01\",\"saldoInicial\":0}");
        return new long[] {natureza, tipoDoc, conta};
    }

    private BigDecimal totalBaixado(long titulo) {
        return jdbc.queryForObject(
                "SELECT COALESCE(SUM(valor_baixa), 0) FROM baixa_conta_pagar WHERE conta_pagar_id = ? AND estornado = 0",
                BigDecimal.class, titulo);
    }

    @Test
    void renegociacoesSimultaneasDoMesmoTituloGeramUmaSoRenegociacao() throws Exception {
        long[] b = base();
        long titulo = novoTitulo(b[2], b[0], b[1], "100.00");
        String corpo = "{\"motivo\":\"IT\",\"novasParcelas\":[{\"dataVencimento\":\"2027-01-10\",\"valor\":50.00},"
                + "{\"dataVencimento\":\"2027-02-10\",\"valor\":50.00}]}";
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/contas-pagar/" + titulo + "/renegociar").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo)).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitas = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 200) {
                aceitas++;
            } else {
                assertThat(codigo).as("rejeição limpa").isIn(409, 422);
            }
        }
        pool.shutdown();

        assertThat(aceitas).as("renegociações aceitas").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_pagar WHERE origem_tipo = 'RENEGOCIACAO' AND origem_id = ?",
                Integer.class, titulo)).as("parcelas geradas").isEqualTo(2);
    }

    @Test
    void abatimentoDeDevolucaoEIdempotenteELimitadoAoSaldo() throws Exception {
        long[] b = base();
        long titulo = novoTitulo(b[2], b[0], b[1], "100.00");
        jdbc.update("UPDATE conta_pagar SET origem_tipo = 'COMPRA', origem_id = 900 WHERE id = ?", titulo);
        String corpo = "{\"devolucaoId\":55,\"empresaId\":1,\"pedidoCompraId\":900,\"valor\":130}";
        for (int i = 0; i < 2; i++) {
            String resposta = mvc.perform(post("/api/v1/contas-pagar/abater-devolucao").with(admin())
                    .contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(resposta).containsPattern("\"valorAbatido\":100(\\.0+)?}");
        }
        assertThat(jdbc.queryForObject("SELECT situacao FROM conta_pagar WHERE id = ?", String.class, titulo)).isEqualTo("PAGA");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM baixa_conta_pagar WHERE devolucao_compra_id = 55", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void baixasSimultaneasDoValorTotalAceitamApenasUma() throws Exception {
        long[] b = base();
        long titulo = novoTitulo(b[2], b[0], b[1], "100.00");
        int aceitas = baixarEmParalelo(titulo, b[2], "100.00", 6);
        assertThat(aceitas).as("baixas aceitas").isEqualTo(1);
        assertThat(totalBaixado(titulo)).isEqualByComparingTo("100.00");
    }

    @Test
    void baixasParciaisSimultaneasNuncaSomamMaisQueOTitulo() throws Exception {
        long[] b = base();
        long titulo = novoTitulo(b[2], b[0], b[1], "100.00");
        int aceitas = baixarEmParalelo(titulo, b[2], "40.00", 6);
        assertThat(aceitas).as("baixas aceitas").isLessThanOrEqualTo(2);
        assertThat(totalBaixado(titulo)).as("total baixado").isLessThanOrEqualTo(new BigDecimal("100.00"));
    }
}
