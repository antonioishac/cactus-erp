package br.com.cactusdigital.erp.compras.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import br.com.cactusdigital.erp.common.outbox.EnvioContabil;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Cada cotação aberta gera um pedido só; requisição cancelada não gera pedido. */
@Testcontainers
@SpringBootTest
class GeracaoPedidoCompraIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean br.com.cactusdigital.erp.compras.client.CadastroClient cadastroClient;
    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean EnvioContabil envioContabil;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(
                new SimpleGrantedAuthority("COMPRAS_GERENCIAR"), new SimpleGrantedAuthority("COMPRAS_RECEBER"),
                new SimpleGrantedAuthority("COMPRAS_CONSULTAR"), new SimpleGrantedAuthority("COMPRAS_COTAR"),
                new SimpleGrantedAuthority("COMPRAS_REQUISITAR"));
    }

    private String enviar(String url, String json) throws Exception {
        return mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static long primeiroId(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertThat(m.find()).as("id em %s", json).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void encerraSaldoDePedidoParcialCobrandoSoORecebido() throws Exception {
        long pedido = primeiroId(enviar("/api/v1/pedidos",
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":1,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\",\"dataPedido\":\"2026-01-10\",\"valorFrete\":10}"),
                "\"id\":(\\d+)");
        enviar("/api/v1/pedidos/" + pedido + "/itens", "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":9}");
        enviar("/api/v1/pedidos/" + pedido + "/enviar", "");
        String motivo = "{\"motivo\":\"sem estoque\"}";
        assertThat(status("/api/v1/pedidos/" + pedido + "/encerrar-saldo", motivo)).isEqualTo(409);
        jdbc.update("UPDATE pedido_compra_item SET quantidade_recebida = 4 WHERE pedido_id = ?", pedido);
        jdbc.update("UPDATE pedido_compra SET situacao = 'PARCIALMENTE_RECEBIDO' WHERE id = ?", pedido);

        assertThat(enviar("/api/v1/pedidos/" + pedido + "/encerrar-saldo", motivo)).contains("RECEBIDO_TOTAL");

        var captor = org.mockito.ArgumentCaptor.forClass(br.com.cactusdigital.erp.compras.client.GerarContasPagarClientRequest.class);
        org.mockito.Mockito.verify(financeiroClient).gerarContasPagar(captor.capture());
        assertThat(captor.getValue().parcelas().getFirst().valor()).isEqualByComparingTo("40");
    }

    @Test
    void acimaDoSegundoLimiteExigeDoisAprovadoresDiferentes() throws Exception {
        jdbc.update("REPLACE INTO configuracao_compras_empresa (empresa_id, limite_dupla_aprovacao, data_criacao, data_atualizacao) VALUES (1, 1000, NOW(), NOW())");
        long pedido = primeiroId(enviar("/api/v1/pedidos",
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":1,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\"}"),
                "\"id\":(\\d+)");
        enviar("/api/v1/pedidos/" + pedido + "/itens", "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":200}");
        assertThat(enviar("/api/v1/pedidos/" + pedido + "/enviar", "")).contains("AGUARDANDO_APROVACAO");

        assertThat(aprovar(pedido, 1L).getContentAsString()).contains("AGUARDANDO_APROVACAO");
        assertThat(aprovar(pedido, 1L).getStatus()).isEqualTo(409);
        assertThat(aprovar(pedido, 2L).getContentAsString()).contains("ENVIADO");
        jdbc.update("DELETE FROM configuracao_compras_empresa");
    }

    private org.springframework.mock.web.MockHttpServletResponse aprovar(long pedido, long usuario) throws Exception {
        return mvc.perform(post("/api/v1/pedidos/" + pedido + "/aprovar").with(jwt()
                .jwt(j -> j.claim("usuarioId", usuario).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("COMPRAS_APROVAR")))).andReturn().getResponse();
    }

    @Test
    void cotacaoGeraUmPedidoSoMesmoComCliquesSimultaneos() throws Exception {
        long requisicao = requisicao();
        long cotacao = primeiroId(enviar("/api/v1/cotacoes", "{\"requisicaoId\":%d}".formatted(requisicao)), "\"id\":(\\d+)");
        long fornecedor = primeiroId(enviar("/api/v1/cotacoes/" + cotacao + "/fornecedores", "{\"fornecedorId\":1}"),
                "\"id\":(\\d+)");
        enviar("/api/v1/cotacoes/" + cotacao + "/fornecedores/" + fornecedor + "/itens",
                "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":5}");
        String url = "/api/v1/cotacoes/" + cotacao + "/fornecedores/" + fornecedor + "/gerar-pedido";

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return status(url, "{\"empresaId\":1,\"tipo\":\"NORMAL\"}");
            }));
        }
        largada.countDown();
        List<Integer> codigos = new ArrayList<>();
        for (Future<Integer> r : respostas) {
            codigos.add(r.get());
        }
        pool.shutdown();

        assertThat(codigos).filteredOn(c -> c < 300).as("pedidos gerados").hasSize(1);
        assertThat(codigos).filteredOn(c -> c >= 300).containsOnly(409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pedido_compra WHERE origem_id = ? AND origem_tipo = 'COTACAO'",
                Integer.class, cotacao)).isEqualTo(1);
    }

    @Test
    void requisicaoCanceladaNaoGeraPedido() throws Exception {
        long requisicao = requisicao();
        enviar("/api/v1/requisicoes/" + requisicao + "/cancelar", "{}");

        assertThat(status("/api/v1/pedidos", ("{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":1,\"colaboradorId\":1,"
                + "\"origemTipo\":\"REQUISICAO\",\"origemId\":%d}").formatted(requisicao))).isEqualTo(409);
    }

    @Test
    void excluiItemEFornecedorLancadosErradoNaCotacaoAberta() throws Exception {
        long cotacao = primeiroId(enviar("/api/v1/cotacoes", "{\"requisicaoId\":%d}".formatted(requisicao())), "\"id\":(\\d+)");
        long fornecedor = primeiroId(enviar("/api/v1/cotacoes/" + cotacao + "/fornecedores", "{\"fornecedorId\":2}"),
                "\"id\":(\\d+)");
        String base = "/api/v1/cotacoes/" + cotacao + "/fornecedores/" + fornecedor;
        long item = primeiroId(enviar(base + "/itens", "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":5}"),
                "\"itens\":\\[\\{\"id\":(\\d+)");
        enviar(base + "/link", "");

        assertThat(excluir(base + "/itens/" + item)).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT valor_total FROM fornecedor_cotacao WHERE id = ?", BigDecimal.class, fornecedor))
                .isEqualByComparingTo("0");
        assertThat(excluir(base)).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM fornecedor_cotacao WHERE cotacao_id = ?", Integer.class, cotacao))
                .isZero();
    }

    private int excluir(String url) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url).with(operador()))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void pdfDoPedidoEListaDeAtrasados() throws Exception {
        long pedido = primeiroId(enviar("/api/v1/pedidos",
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":7,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\","
                        + "\"dataPedido\":\"2026-01-02\",\"dataPrevistaEntrega\":\"2026-01-10\"}"), "\"id\":(\\d+)");
        enviar("/api/v1/pedidos/" + pedido + "/itens", "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":9}");
        String atrasados = "/api/v1/pedidos?atrasados=true&fornecedorId=7";
        assertThat(ler(atrasados).getContentAsString()).doesNotContain("\"id\":" + pedido + ",");
        enviar("/api/v1/pedidos/" + pedido + "/enviar", "");
        assertThat(ler(atrasados).getContentAsString()).contains("\"id\":" + pedido + ",");

        var pdf = ler("/api/v1/pedidos/" + pedido + "/pdf");
        assertThat(pdf.getStatus()).isEqualTo(200);
        assertThat(new String(pdf.getContentAsByteArray(), 0, 4)).isEqualTo("%PDF");
        assertThat(status("/api/v1/pedidos/" + pedido + "/email", "{}")).isEqualTo(422); // sem SMTP configurado
    }

    private org.springframework.mock.web.MockHttpServletResponse ler(String url) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url).with(operador()))
                .andReturn().getResponse();
    }

    private long requisicao() throws Exception {
        return primeiroId(enviar("/api/v1/requisicoes",
                "{\"colaboradorId\":1,\"tipo\":\"INTERNA\",\"itens\":[{\"produtoId\":1,\"quantidade\":10}]}"), "\"id\":(\\d+)");
    }

    private int status(String url, String json) throws Exception {
        return mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getStatus();
    }
}
