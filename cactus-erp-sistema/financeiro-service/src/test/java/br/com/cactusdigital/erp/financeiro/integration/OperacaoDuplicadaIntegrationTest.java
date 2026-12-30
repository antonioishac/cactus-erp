package br.com.cactusdigital.erp.financeiro.integration;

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

/** Duplo clique em resgate, cheque ou baixa de cartão lança o dinheiro na conta uma vez só. */
@Testcontainers
@SpringBootTest
class OperacaoDuplicadaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false");
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @Autowired br.com.cactusdigital.erp.financeiro.service.TituloRecorrenteAgendamento agendamento;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor tesoureiro() {
        return jwt().authorities(new SimpleGrantedAuthority("CAIXA_MOVIMENTAR"), new SimpleGrantedAuthority("CAIXA_GERENCIAR"),
                new SimpleGrantedAuthority("FINANCEIRO_LANCAR"));
    }

    @Test
    void recorrenciaGeraUmTituloPorCompetencia() throws Exception {
        criar(json("/api/v1/titulos-recorrentes",
                "{\"empresaId\":1,\"tipo\":\"PAGAR\",\"pessoaId\":1,\"naturezaFinanceiraId\":1,\"tipoDocumentoId\":1,"
                        + "\"descricao\":\"Aluguel\",\"valor\":10,\"diaVencimento\":31,\"inicio\":\"2026-02\",\"ativo\":true}"));
        for (int i = 0; i < 2; i++) {
            mvc.perform(json("/api/v1/titulos-recorrentes/gerar", "{\"empresaId\":1,\"competencia\":\"2026-02\"}")
                    .with(tesoureiro())).andExpect(status().isOk());
        }
        assertThat(jdbc.queryForList("select data_vencimento from conta_pagar where descricao = 'Aluguel'", java.sql.Date.class))
                .containsExactly(java.sql.Date.valueOf("2026-02-28"));
    }

    @Test
    void agendamentoGeraOMesCorrenteUmaVezPorEmpresa() throws Exception {
        for (int empresa = 7; empresa <= 8; empresa++) {
            criar(json("/api/v1/titulos-recorrentes",
                    "{\"empresaId\":" + empresa + ",\"tipo\":\"PAGAR\",\"pessoaId\":1,\"naturezaFinanceiraId\":1,"
                            + "\"tipoDocumentoId\":1,\"descricao\":\"Internet\",\"valor\":10,\"diaVencimento\":5,"
                            + "\"inicio\":\"2020-01\",\"ativo\":true}"));
        }
        agendamento.rodar();
        agendamento.rodar();
        assertThat(jdbc.queryForList("select empresa_id from conta_pagar where descricao = 'Internet' order by 1", Long.class))
                .containsExactly(7L, 8L);
    }

    @Test
    void resgateSimultaneoEntraUmaVez() throws Exception {
        long conta = conta();
        long aplicacao = criar(json("/api/v1/aplicacoes-financeiras",
                "{\"contaBancariaId\":%d,\"tipoAplicacao\":\"CDB\",\"valorAplicado\":100}".formatted(conta)));

        umaAceita(409, "/api/v1/aplicacoes-financeiras/" + aplicacao + "/resgatar", "{\"valorResgatado\":110}");

        assertThat(entradas(conta)).isEqualByComparingTo("110");
    }

    @Test
    void compensacaoSimultaneaDeChequeEmitidoSaiUmaVez() throws Exception {
        long conta = conta();
        long cheque = criar(json("/api/v1/cheques-emitidos",
                "{\"contaBancariaId\":%d,\"numero\":\"1\",\"dataEmissao\":\"2026-12-01\",\"valor\":40}".formatted(conta)));

        umaAceita(409, "/api/v1/cheques-emitidos/" + cheque + "/compensar", "{}");

        assertThat(movimentado(conta, "SAIDA")).isEqualByComparingTo("40");
    }

    @Test
    void descontoSimultaneoDeChequeRecebidoEntraUmaVez() throws Exception {
        long conta = conta();
        long cheque = criar(json("/api/v1/cheques-recebidos",
                "{\"nomeEmitente\":\"Fulano\",\"dataEmissao\":\"2026-12-01\",\"valor\":75}"));

        umaAceita(409, "/api/v1/cheques-recebidos/" + cheque + "/descontar", "{\"contaBancariaId\":%d}".formatted(conta));

        assertThat(entradas(conta)).isEqualByComparingTo("75");
    }

    @Test
    void baixaSimultaneaDeCartaoEntraUmaVez() throws Exception {
        long conta = conta();
        mvc.perform(json("/api/v1/pdv/vendas/recebiveis", """
                {"registroId":8001,"empresaId":1,"pdvDispositivoId":"PDV-IT","dataVenda":"2026-12-01",
                 "pagamentos":[{"ordem":1,"codigoPagamentoNfce":"03","valor":50,"tefTransacaoId":"TEF-8001",
                 "bandeira":"VISA","parcelas":1}]}""").with(tesoureiro())).andExpect(status().isOk());
        long recebivel = jdbc.queryForObject("SELECT id FROM recebivel_cartao WHERE venda_registro_id = 8001", Long.class);

        umaAceita(409, "/api/v1/recebiveis-cartao/" + recebivel + "/baixa",
                "{\"dataRecebimento\":\"2026-12-10\",\"valorRecebido\":48,\"contaBancariaId\":%d}".formatted(conta));

        assertThat(entradas(conta)).isEqualByComparingTo("48");
    }

    @Test
    void devolucaoParcialDaLojaReduzOTituloUmaVezSo() throws Exception {
        criar(json("/api/v1/contas-receber/de-pedido-loja",
                "{\"pedidoId\":9001,\"empresaId\":1,\"clienteId\":1,\"valor\":41,\"dataEmissao\":\"2026-12-01\",\"dataVencimento\":\"2026-12-02\"}"));
        for (int i = 0; i < 2; i++) {
            mvc.perform(json("/api/v1/contas-receber/de-pedido-loja/9001/ajustar-valor", "{\"valor\":23}").with(tesoureiro()))
                    .andExpect(status().isOk());
        }

        assertThat(jdbc.queryForObject("SELECT valor_saldo FROM conta_receber WHERE origem_tipo = 'PEDIDO_LOJA' AND origem_id = 9001",
                BigDecimal.class)).isEqualByComparingTo("23");
    }

    @Test
    void acertoDoEntregadorBaixaOTituloDaLojaUmaVez() throws Exception {
        long conta = conta();
        criar(json("/api/v1/contas-receber/de-pedido-loja",
                "{\"pedidoId\":9002,\"empresaId\":1,\"clienteId\":1,\"valor\":30,\"dataEmissao\":\"2026-12-01\",\"dataVencimento\":\"2026-12-01\"}"));
        String url = "/api/v1/contas-receber/de-pedido-loja/9002/receber";
        String corpo = "{\"contaBancariaId\":%d}".formatted(conta);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            respostas.add(pool.submit(() -> mvc.perform(json(url, corpo).with(tesoureiro())).andReturn().getResponse().getStatus()));
        }
        for (Future<Integer> r : respostas) {
            r.get();
        }
        pool.shutdown();
        mvc.perform(json(url, corpo).with(tesoureiro())).andExpect(status().isOk());

        assertThat(entradas(conta)).isEqualByComparingTo("30");
        assertThat(jdbc.queryForObject("SELECT situacao FROM conta_receber WHERE origem_tipo = 'PEDIDO_LOJA' AND origem_id = 9002",
                String.class)).isEqualTo("PAGA");
    }

    @Test
    void taxaDoEntregadorSaiDaContaUmaVez() throws Exception {
        long conta = conta();
        String url = "/api/v1/movimentos-caixa-banco/taxa-entregador";
        String corpo = "{\"pedidoId\":9003,\"empresaId\":1,\"contaBancariaId\":%d,\"valor\":6}".formatted(conta);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            respostas.add(pool.submit(() -> mvc.perform(json(url, corpo).with(tesoureiro())).andReturn().getResponse().getStatus()));
        }
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(200);
        }
        pool.shutdown();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimento_caixa_banco WHERE origem_tipo = 'TAXA_ENTREGADOR' "
                + "AND origem_id = 9003 AND tipo_movimento = 'SAIDA' AND conta_bancaria_id = ?", Integer.class, conta)).isEqualTo(1);
    }

    @Test
    void faltaDeCaixaListaSoSaidaDeConferenciaDaEmpresa() throws Exception {
        long conta = conta();
        for (String[] m : new String[][] {{"SAIDA", "CONFERENCIA_CAIXA_PDV", "12"}, {"ENTRADA", "CONFERENCIA_CAIXA_PDV", "5"},
                {"SAIDA", "SANGRIA_PDV", "7"}}) {
            jdbc.update("INSERT INTO movimento_caixa_banco (conta_bancaria_id, tipo_movimento, origem_tipo, data_movimento, valor, "
                    + "saldo_anterior, saldo_posterior, conciliado, data_criacao, data_atualizacao) "
                    + "VALUES (?,?,?,CURRENT_DATE,?,0,0,0,NOW(6),NOW(6))", conta, m[0], m[1], m[2]);
        }

        String faltas = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/movimentos-caixa-banco/faltas-caixa?empresaId=1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("CAIXA_CONSULTAR"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(faltas).contains("\"valor\":12").doesNotContain("\"valor\":5", "\"valor\":7");
    }

    private long conta() throws Exception {
        return criar(json("/api/v1/contas-bancarias",
                "{\"empresaId\":1,\"tipo\":\"CAIXA_INTERNO\",\"nome\":\"Conta %d\",\"dataSaldoInicial\":\"2026-01-01\",\"saldoInicial\":1000}"
                        .formatted(System.nanoTime() % 100000)));
    }

    private BigDecimal entradas(long conta) {
        return movimentado(conta, "ENTRADA");
    }

    private BigDecimal movimentado(long conta, String tipo) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(valor),0) FROM movimento_caixa_banco "
                + "WHERE conta_bancaria_id = ? AND tipo_movimento = ?", BigDecimal.class, conta, tipo);
    }

    private static MockHttpServletRequestBuilder json(String url, String corpo) {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private long criar(MockHttpServletRequestBuilder requisicao) throws Exception {
        String criado = mvc.perform(requisicao.with(tesoureiro()))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criado);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    private void umaAceita(int recusa, String url, String corpo) throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(json(url, corpo).with(tesoureiro())).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        List<Integer> codigos = new ArrayList<>();
        for (Future<Integer> r : respostas) {
            codigos.add(r.get());
        }
        pool.shutdown();
        assertThat(codigos).filteredOn(c -> c == 200).as("aceitas em %s", url).hasSize(1);
        assertThat(codigos).filteredOn(c -> c != 200).containsOnly(recusa);
    }
}
