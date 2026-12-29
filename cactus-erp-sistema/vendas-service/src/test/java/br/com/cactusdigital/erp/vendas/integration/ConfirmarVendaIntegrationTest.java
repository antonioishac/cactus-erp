package br.com.cactusdigital.erp.vendas.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.vendas.client.ContabilidadeClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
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
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Confirmação de venda com MySQL real (estoque/financeiro/contabilidade mockados): confirmar duas vezes não baixa estoque duas vezes. */
@Testcontainers
@SpringBootTest
class ConfirmarVendaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean br.com.cactusdigital.erp.vendas.client.DisponibilidadeFilialClient disponibilidadeClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean br.com.cactusdigital.erp.vendas.client.FiscalClient fiscalClient;
    @MockitoBean ContabilidadeClient contabilidadeClient;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        Mockito.reset(estoqueClient, financeiroClient, contabilidadeClient, fiscalClient);
        Mockito.when(estoqueClient.empresaDoDeposito(1L)).thenReturn(1L);
    }

    private static volatile long empresaDoToken = 1L;

    @org.junit.jupiter.api.AfterEach
    void voltarEmpresa() {
        empresaDoToken = 1L;
    }

    private static RequestPostProcessor vendedor() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", empresaDoToken)).authorities(
                new SimpleGrantedAuthority("VENDAS_VENDER"), new SimpleGrantedAuthority("VENDAS_GERENCIAR"),
                new SimpleGrantedAuthority("VENDAS_CONSULTAR"), new SimpleGrantedAuthority("VENDAS_ORCAR"),
                new SimpleGrantedAuthority("VENDAS_CANCELAR"));
    }

    private String enviar(String url, String json) throws Exception {
        return mvc.perform(post(url).with(vendedor()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static long id(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        assertThat(m.find()).as("id em %s", json).isTrue();
        return Long.parseLong(m.group(1));
    }

    /** Venda RASCUNHO com 1 item (3 unidades, depósito 1); devolve o id. */
    private long vendaComItem() throws Exception {
        long condicao = id(enviar("/api/v1/condicoes-pagamento", """
                {"nome":"IT 1x","situacao":"ATIVO","parcelas":[{"parcela":1,"dias":30}]}
                """));
        long vendedor = id(enviar("/api/v1/vendedores", """
                {"colaboradorId":%d,"situacao":"ATIVO"}
                """.formatted(System.nanoTime() % 1_000_000)));
        long venda = id(enviar("/api/v1/vendas", """
                {"empresaId":1,"condicoesPagamentoId":%d,"notaFiscalTipoId":1,"vendedorId":%d,"clienteId":1,"formaPagamentoId":1}
                """.formatted(condicao, vendedor)));
        enviar("/api/v1/vendas/" + venda + "/itens", "{\"produtoId\":1,\"depositoId\":1,\"quantidade\":3,\"valorUnitario\":10.00}");
        return venda;
    }

    @Test
    void pedidoDaLojaViraUmaVendaSoSemEstoqueNemTitulo() throws Exception {
        long condicao = id(enviar("/api/v1/condicoes-pagamento", """
                {"nome":"IT loja","situacao":"ATIVO","parcelas":[{"parcela":1,"dias":0}]}
                """));
        long vendedor = id(enviar("/api/v1/vendedores", """
                {"colaboradorId":%d,"situacao":"ATIVO"}
                """.formatted(System.nanoTime() % 1_000_000)));
        String corpo = """
                {"pedidoId":900,"empresaId":1,"clienteId":1,"vendedorId":%d,"condicoesPagamentoId":%d,"notaFiscalTipoId":1,
                 "formaPagamentoId":1,"dataVenda":"2026-12-29","valorFrete":5,"valorTotal":22,
                 "itens":[{"produtoId":1,"depositoId":1,"quantidade":2,"valorUnitario":10}]}
                """.formatted(vendedor, condicao);
        var loja = jwt().authorities(new SimpleGrantedAuthority("VENDAS_PEDIDO_LOJA"));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/vendas/de-pedido-loja").with(loja).contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isOk());
        }
        assertThat(jdbc.queryForObject("""
                SELECT CONCAT(COUNT(*), ':', MAX(situacao), ':', ROUND(MAX(valor_total)), ':', ROUND(MAX(valor_desconto)))
                FROM venda_cabecalho WHERE pedido_loja_id = 900
                """, String.class)).isEqualTo("1:CONFIRMADA:22:3");
        long venda = jdbc.queryForObject("SELECT id FROM venda_cabecalho WHERE pedido_loja_id = 900", Long.class);
        mvc.perform(post("/api/v1/vendas/" + venda + "/cancelar").with(vendedor())).andExpect(status().isConflict());

        // devolução parcial: repetir o ajuste não reduz de novo
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/vendas/de-pedido-loja/900/ajustar-valor").with(loja)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"valorTotal\":12,\"itens\":[{\"produtoId\":1,\"quantidade\":1,\"valorUnitario\":10}]}"))
                    .andExpect(status().isNoContent());
        }
        assertThat(jdbc.queryForObject("""
                SELECT CONCAT(ROUND(c.valor_total), ':', ROUND(SUM(i.quantidade)), ':', ROUND(MAX(c.valor_subtotal)))
                FROM venda_cabecalho c JOIN venda_item i ON i.venda_id = c.id WHERE c.id = ? GROUP BY c.id
                """, String.class, venda)).isEqualTo("12:1:10");

        mvc.perform(post("/api/v1/vendas/de-pedido-loja/900/cancelar").with(loja)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT situacao FROM venda_cabecalho WHERE id = ?", String.class, venda))
                .isEqualTo("CANCELADA");
        Mockito.verifyNoInteractions(estoqueClient, financeiroClient);
    }

    @Test
    void naoConfirmaProdutoQueAFilialNaoVende() throws Exception {
        long venda = vendaComItem();
        Mockito.when(disponibilidadeClient.indisponiveis(Mockito.eq(1L), Mockito.any())).thenReturn(java.util.List.of(1L));

        mvc.perform(post("/api/v1/vendas/" + venda + "/confirmar").with(vendedor()))
                .andExpect(status().isUnprocessableEntity());

        Mockito.verify(estoqueClient, Mockito.never()).registrarSaida(Mockito.any());
    }

    @Test
    void apontaOperadorDoPdvQueCancelaMuitoMaisQueOsDemais() throws Exception {
        empresaDoToken = 77L;
        for (int i = 0; i < 20; i++) {
            vendaPdv(1000 + i, 1, i < 5 ? "CANCELADA" : "FECHADA");
            vendaPdv(2000 + i, 2, "FECHADA");
        }
        String url = "/api/v1/vendas-pdv/anomalias?empresaId=77";

        String resposta = mvc.perform(get(url).with(vendedor())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(resposta).contains("\"pdvOperadorId\":1", "\"tipo\":\"CANCELAMENTO\"", "\"percentualOperador\":25.00")
                .doesNotContain("\"pdvOperadorId\":2", "DESCONTO");
        mvc.perform(get(url).with(jwt().authorities(new SimpleGrantedAuthority("VENDAS_CONSULTAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void apontaItemVendidoBemAbaixoDoPrecoMedio() throws Exception {
        empresaDoToken = 77L;
        for (int i = 0; i < 10; i++) {
            vendaPdv(3000 + i, 3, "FECHADA");
            jdbc.update("""
                    INSERT INTO venda_pdv_item (venda_pdv_id, numero_item, produto_id, quantidade, valor_unitario, valor_total,
                        data_criacao, data_atualizacao)
                    SELECT id, 1, 555, 1, 10, ?, NOW(6), NOW(6) FROM venda_pdv WHERE registro_sincronizacao_id = ?
                    """, i == 0 ? 2 : 10, 3000 + i);
        }

        String resposta = mvc.perform(get("/api/v1/vendas-pdv/anomalias/precos?empresaId=77").with(vendedor()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(resposta).containsOnlyOnce("\"itemId\"")
                .contains("\"produtoId\":555", "\"precoPraticado\":2.00", "\"precoMedio\":9.20");
    }

    private void vendaPdv(long registro, long operador, String situacao) {
        jdbc.update("""
                INSERT INTO venda_pdv (empresa_id, registro_sincronizacao_id, id_origem, pdv_caixa_id, pdv_dispositivo_id,
                    pdv_operador_id, data_hora_venda, origem_venda, situacao, valor_total_produtos, valor_final,
                    valor_recebido, data_criacao, data_atualizacao)
                VALUES (77, ?, ?, 1, 'D1', ?, NOW(6), 'BALCAO', ?, 10, 10, 10, NOW(6), NOW(6))
                """, registro, "V" + registro, operador, situacao);
    }

    @Test
    void gerarVendaDoMesmoOrcamentoEmParaleloCriaUmaVendaSo() throws Exception {
        long condicao = id(enviar("/api/v1/condicoes-pagamento", """
                {"nome":"IT orc","situacao":"ATIVO","parcelas":[{"parcela":1,"dias":30}]}
                """));
        long vendedor = id(enviar("/api/v1/vendedores", """
                {"colaboradorId":%d,"situacao":"ATIVO"}
                """.formatted(System.nanoTime() % 1_000_000)));
        long orcamento = id(enviar("/api/v1/orcamentos", """
                {"condicoesPagamentoId":%d,"vendedorId":%d,"clienteId":1}
                """.formatted(condicao, vendedor)));
        enviar("/api/v1/orcamentos/" + orcamento + "/itens", "{\"produtoId\":1,\"quantidade\":2,\"valorUnitario\":10.00}");
        enviar("/api/v1/orcamentos/" + orcamento + "/enviar", "{}");
        enviar("/api/v1/orcamentos/" + orcamento + "/aprovar", "{}");

        String corpo = "{\"empresaId\":1,\"notaFiscalTipoId\":1,\"formaPagamentoId\":1}";
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/orcamentos/" + orcamento + "/gerar-venda").with(vendedor())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo)).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            assertThat(codigo).as("status da geração de venda").isIn(200, 201, 409, 422);
        }
        pool.shutdown();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM venda_cabecalho WHERE venda_orcamento_id = ?", Integer.class, orcamento))
                .as("vendas geradas do orçamento").isEqualTo(1);
    }

    @Test
    void confirmacoesSimultaneasDaMesmaVendaBaixamOEstoqueUmaVezSo() throws Exception {
        long venda = vendaComItem();

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/vendas/" + venda + "/confirmar").with(vendedor()))
                        .andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int confirmadas = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 200) {
                confirmadas++;
            } else {
                assertThat(codigo).as("status da confirmação rejeitada").isIn(409, 422);
            }
        }
        pool.shutdown();

        assertThat(confirmadas).as("confirmações aceitas").isEqualTo(1);
        verify(estoqueClient, atLeast(0)).registrarSaida(any(EstoqueMovimentoClientRequest.class));
        // A saída de estoque do item (1 item) acontece exatamente uma vez.
        Mockito.verify(estoqueClient, Mockito.times(1)).registrarSaida(any(EstoqueMovimentoClientRequest.class));
        assertThat(jdbc.queryForObject("SELECT situacao FROM venda_cabecalho WHERE id = ?", String.class, venda))
                .isEqualTo("CONFIRMADA");
    }

    @Test
    void cancelarVendaConfirmadaDevolveEstoqueCancelaContasECancelaComissoes() throws Exception {
        long venda = vendaComItem();
        mvc.perform(post("/api/v1/vendas/" + venda + "/confirmar").with(vendedor())).andExpect(status().isOk());

        mvc.perform(post("/api/v1/vendas/" + venda + "/cancelar").with(vendedor())).andExpect(status().isOk());

        Mockito.verify(estoqueClient, Mockito.times(1)).registrarEntrada(any(EstoqueMovimentoClientRequest.class));
        Mockito.verify(financeiroClient, Mockito.times(1)).cancelarContasDeVenda(venda);
        assertThat(jdbc.queryForObject("SELECT situacao FROM venda_cabecalho WHERE id = ?", String.class, venda))
                .isEqualTo("CANCELADA");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda_comissao WHERE venda_id = ? AND situacao <> 'CANCELADO'", Integer.class, venda))
                .isZero();
    }

    @Test
    void cancelarVendaComTituloBaixadoFicaConfirmadaERepoeAsaida() throws Exception {
        long venda = vendaComItem();
        mvc.perform(post("/api/v1/vendas/" + venda + "/confirmar").with(vendedor())).andExpect(status().isOk());
        Mockito.doThrow(new br.com.cactusdigital.erp.common.exception.ConflictException(
                        br.com.cactusdigital.erp.vendas.exception.VendasErrorCode.VENDA_CANCELAMENTO_TITULO_COM_BAIXA))
                .when(financeiroClient).cancelarContasDeVenda(venda);

        mvc.perform(post("/api/v1/vendas/" + venda + "/cancelar").with(vendedor())).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT situacao FROM venda_cabecalho WHERE id = ?", String.class, venda))
                .isEqualTo("CONFIRMADA");
        // 1 saída da confirmação + 1 saída de compensação (repõe a baixa desfeita pela entrada do cancelamento).
        Mockito.verify(estoqueClient, Mockito.times(2)).registrarSaida(any(EstoqueMovimentoClientRequest.class));
    }
}
