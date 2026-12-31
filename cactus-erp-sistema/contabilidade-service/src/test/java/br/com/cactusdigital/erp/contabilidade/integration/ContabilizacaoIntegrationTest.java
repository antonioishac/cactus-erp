package br.com.cactusdigital.erp.contabilidade.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.service.RegraContabilizacaoService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Motor contábil de ponta a ponta com MySQL real (migrations Flyway + validate do Hibernate). */
@Testcontainers
@SpringBootTest
class ContabilizacaoIntegrationTest {

    private static final long EMPRESA = 1L;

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
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired RegraContabilizacaoService regraService;

    private org.springframework.test.web.servlet.request.RequestPostProcessor lancador() {
        return jwt().authorities(new SimpleGrantedAuthority("CONTABIL_LANCAR"));
    }

    private String evento(String evento, long origemId, String valor) {
        return """
                {"empresaId":%d,"evento":"%s","origemId":%d,"valor":%s,"dataLancamento":"2026-12-01","numeroDocumento":"DOC1"}
                """.formatted(EMPRESA, evento, origemId, valor);
    }

    @Test
    void semRegraAtivaRetorna422() throws Exception {
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador()).contentType(MediaType.APPLICATION_JSON)
                        .content(evento("VENDA_FATURADA", 900, "10.00")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void contabilizaIdempotenteEEstornaInvertendoPartidas() throws Exception {
        List<Long> contas = jdbc.queryForList(
                "SELECT id FROM plano_conta WHERE empresa_id = ? AND conta_analitica = 1 ORDER BY id LIMIT 2", Long.class, EMPRESA);
        assertThat(contas).hasSize(2);
        EventoContabil ev = EventoContabil.CONTA_RECEBER_BAIXADA;
        regraService.criar(new RegraContabilizacaoRequest(EMPRESA, ev, "Teste IT", contas.get(0), contas.get(1), null,
                "Baixa {origemId}", null));

        String corpo = evento(ev.name(), 501, "100.00");
        var criado = mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.partidas.length()").value(2))
                .andReturn().getResponse().getContentAsString();

        // Reenvio: idempotente (200), sem novo lançamento.
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lancamento_contabil WHERE origem_id = 501", Integer.class)).isEqualTo(1);

        String estorno = """
                {"empresaId":%d,"evento":"%s","origemId":501,"motivo":"cancelamento"}
                """.formatted(EMPRESA, ev.name());
        mvc.perform(post("/api/v1/contabilizacao/eventos/estorno").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(estorno))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/contabilizacao/eventos/estorno").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(estorno))
                .andExpect(status().isOk());

        // Origem estornada não volta a ser contabilizada.
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict());
        assertThat(criado).contains("partidas");
    }

    @Test
    void estornosSimultaneosGeramUmLancamentoInversoSo() throws Exception {
        List<Long> contas = jdbc.queryForList(
                "SELECT id FROM plano_conta WHERE empresa_id = ? AND conta_analitica = 1 ORDER BY id LIMIT 2", Long.class, EMPRESA);
        EventoContabil ev = EventoContabil.CONTA_PAGAR_BAIXADA;
        regraService.criar(new RegraContabilizacaoRequest(EMPRESA, ev, "Estorno IT", contas.get(0), contas.get(1), null,
                "Pagamento {origemId}", null));
        String estornoEvento = """
                {"empresaId":%d,"evento":"%s","origemId":%%d,"motivo":"duplo clique"}
                """.formatted(EMPRESA, ev.name());

        for (long origem : new long[] {601, 602}) {
            mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                    .contentType(MediaType.APPLICATION_JSON).content(evento(ev.name(), origem, "10.00")))
                    .andExpect(status().isCreated());
        }
        Long manual = jdbc.queryForObject("SELECT id FROM lancamento_contabil WHERE origem_id = 601", Long.class);

        simultaneas(() -> post("/api/v1/lancamentos-contabeis/" + manual + "/estornar")
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"duplo clique\"}"));
        simultaneas(() -> post("/api/v1/contabilizacao/eventos/estorno")
                .contentType(MediaType.APPLICATION_JSON).content(estornoEvento.formatted(602)));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lancamento_contabil WHERE origem_id = 601", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lancamento_contabil WHERE origem_id = 602", Integer.class)).isEqualTo(2);
    }

    @Test
    void devolucaoParcialEstornaProporcionalmenteSemRepetir() throws Exception {
        List<Long> contas = jdbc.queryForList(
                "SELECT id FROM plano_conta WHERE empresa_id = ? AND conta_analitica = 1 ORDER BY id LIMIT 2", Long.class, EMPRESA);
        EventoContabil ev = EventoContabil.COMPRA_RECEBIDA;
        regraService.criar(new RegraContabilizacaoRequest(EMPRESA, ev, "Parcial IT", contas.get(0), contas.get(1), null,
                "Compra {origemId}", null));
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                .contentType(MediaType.APPLICATION_JSON).content(evento(ev.name(), 701, "100.00")))
                .andExpect(status().isCreated());

        ajustar(ev, "70.00", status().isCreated());
        ajustar(ev, "70.00", status().isOk());
        ajustar(ev, "90.00", status().isOk()); // reenvio atrasado não desfaz
        ajustar(ev, "40.00", status().isCreated());
        assertThat(debitosEstornados()).isEqualByComparingTo("60.00");

        mvc.perform(post("/api/v1/contabilizacao/eventos/estorno").with(lancador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaId":%d,"evento":"%s","origemId":701,"motivo":"cancelada"}
                                """.formatted(EMPRESA, ev.name())))
                .andExpect(status().isCreated());
        assertThat(debitosEstornados()).isEqualByComparingTo("100.00");
        ajustar(ev, "10.00", status().isOk());
    }

    private void ajustar(EventoContabil ev, String valorFinal, org.springframework.test.web.servlet.ResultMatcher esperado)
            throws Exception {
        mvc.perform(post("/api/v1/contabilizacao/eventos/ajuste").with(lancador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaId":%d,"evento":"%s","origemId":701,"valorFinal":%s,"motivo":"devolução"}
                                """.formatted(EMPRESA, ev.name(), valorFinal)))
                .andExpect(esperado);
    }

    private java.math.BigDecimal debitosEstornados() {
        return jdbc.queryForObject("SELECT SUM(p.valor) FROM partida_contabil p JOIN lancamento_contabil l "
                + "ON l.id = p.lancamento_contabil_id WHERE p.tipo_partida = 'DEBITO' AND l.origem_id = 701 "
                + "AND l.estorno_de_id IS NOT NULL", java.math.BigDecimal.class);
    }

    private void simultaneas(java.util.function.Supplier<org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder> requisicao)
            throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(6);
        var largada = new java.util.concurrent.CountDownLatch(1);
        var respostas = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 6; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(requisicao.get().with(lancador())).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (var r : respostas) {
            assertThat(r.get()).isIn(200, 201, 409);
        }
        pool.shutdown();
    }

    @Test
    void eventoRecusadoFicaPendenteAcompanhaDevolucaoECancelamentoEReprocessa() throws Exception {
        EventoContabil ev = EventoContabil.PDV_VENDA_FATURADA;
        for (long origem : new long[] {801, 802}) {
            mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                    .contentType(MediaType.APPLICATION_JSON).content(evento(ev.name(), origem, "100.00")))
                    .andExpect(status().isUnprocessableEntity());
        }
        // devolução parcial e cancelamento chegam antes de existir lançamento
        mvc.perform(post("/api/v1/contabilizacao/eventos/ajuste").with(lancador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaId":%d,"evento":"%s","origemId":801,"valorFinal":60.00,"motivo":"devolução"}
                                """.formatted(EMPRESA, ev.name())))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/contabilizacao/eventos/estorno").with(lancador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaId":%d,"evento":"%s","origemId":802,"motivo":"cancelada"}
                                """.formatted(EMPRESA, ev.name())))
                .andExpect(status().isUnprocessableEntity());

        List<Long> contas = jdbc.queryForList(
                "SELECT id FROM plano_conta WHERE empresa_id = ? AND conta_analitica = 1 ORDER BY id LIMIT 2", Long.class, EMPRESA);
        regraService.criar(new RegraContabilizacaoRequest(EMPRESA, ev, "PDV IT", contas.get(0), contas.get(1), null,
                "Venda PDV {origemId}", null));

        mvc.perform(post("/api/v1/contabilizacao/pendencias/reprocessar").param("empresaId", "1").with(lancador()))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT valor_evento FROM lancamento_contabil WHERE evento_contabil = ? AND origem_id = 801",
                java.math.BigDecimal.class, ev.name())).isEqualByComparingTo("60.00");
        assertThat(jdbc.queryForList("SELECT origem_id FROM evento_contabil_pendente WHERE evento = ? AND cancelado = 0",
                Long.class, ev.name())).isEmpty();
        // a venda cancelada não volta por reenvio
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(lancador())
                        .contentType(MediaType.APPLICATION_JSON).content(evento(ev.name(), 802, "100.00")))
                .andExpect(status().isConflict());
    }

    @Test
    void semAuthorityRetorna403() throws Exception {
        mvc.perform(post("/api/v1/contabilizacao/eventos").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON).content(evento("VENDA_FATURADA", 1, "1.00")))
                .andExpect(status().isForbidden());
    }
}
