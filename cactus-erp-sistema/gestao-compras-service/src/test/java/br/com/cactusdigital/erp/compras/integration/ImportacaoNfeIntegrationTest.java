package br.com.cactusdigital.erp.compras.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.ContabilidadeClient;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.client.FiscalClient;
import br.com.cactusdigital.erp.compras.client.GerarContasPagarNfeClientRequest;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.service.NfeSintetica;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@SpringBootTest
class ImportacaoNfeIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false");
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean FiscalClient fiscalClient;
    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean ContabilidadeClient contabilidadeClient;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM de_para_fornecedor_produto");
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(new CadastroClient.Empresa(1L, NfeSintetica.CNPJ_EMPRESA));
        when(cadastroClient.buscarFornecedorPorDocumento(NfeSintetica.CNPJ_EMITENTE))
                .thenReturn(Optional.of(new CadastroClient.Fornecedor(5L, "Fornecedor", NfeSintetica.CNPJ_EMITENTE)));
        when(cadastroClient.buscarProdutoPorGtin(anyString())).thenAnswer(c -> switch (c.<String>getArgument(0)) {
            case "7890000000017" -> Optional.of(new CadastroClient.Produto(100L, "Em caixa", "7890000000017"));
            case "7890000000024" -> Optional.of(new CadastroClient.Produto(200L, "Avulso", "7890000000024"));
            default -> Optional.empty();
        });
        when(cadastroClient.buscarProduto(anyLong()))
                .thenAnswer(c -> new CadastroClient.Produto(c.getArgument(0), "Produto", null));
        when(fiscalClient.situacaoPorChave(anyLong(), anyString())).thenReturn(Optional.empty());
        when(estoqueClient.buscarDeposito(1L)).thenReturn(new EstoqueClient.Deposito(1L, 1L));
        when(estoqueClient.obterOuCriarLote(anyLong(), anyString(), any(), any())).thenReturn(77L);
    }

    private static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(
                new SimpleGrantedAuthority("COMPRAS_GERENCIAR"), new SimpleGrantedAuthority("COMPRAS_RECEBER"),
                new SimpleGrantedAuthority("COMPRAS_CONSULTAR"));
    }

    private MvcResult chamar(AbstractMockHttpServletRequestBuilder<?> requisicao) throws Exception {
        return mvc.perform(requisicao.with(operador())).andReturn();
    }

    private String ok(AbstractMockHttpServletRequestBuilder<?> requisicao) throws Exception {
        MvcResult r = chamar(requisicao);
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isBetween(200, 204);
        return r.getResponse().getContentAsString();
    }

    private AbstractMockHttpServletRequestBuilder<?> upload(String xml) {
        return multipart("/api/v1/importacoes-nfe")
                .file(new MockMultipartFile("arquivo", "nfe.xml", "application/xml", NfeSintetica.bytes(xml)))
                .param("empresaId", "1");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String corpo) {
        return b.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private long importacaoPronta(int nota) throws Exception {
        return numero(ok(upload(NfeSintetica.xml(nota))), "^\\{\"id\":(\\d+)");
    }

    private static final String CONFIRMAR = "{\"depositoId\":1,\"dataRecebimento\":\"2026-12-22\"}";

    private AbstractMockHttpServletRequestBuilder<?> confirmar(long id, String corpo) {
        return json(post("/api/v1/importacoes-nfe/" + id + "/confirmar"), corpo);
    }

    private long pedidoEnviado() throws Exception {
        long id = numero(ok(json(post("/api/v1/pedidos"),
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":5,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\"}")),
                "\"id\":(\\d+)");
        ok(json(post("/api/v1/pedidos/" + id + "/itens"), "{\"produtoId\":100,\"quantidade\":24,\"valorUnitario\":4.00}"));
        ok(json(post("/api/v1/pedidos/" + id + "/enviar"), "{}"));
        return id;
    }

    private String coluna(String sql, Object... args) {
        return jdbc.queryForObject(sql, String.class, args);
    }

    @Test
    void cadastroForaDoArNaImportacaoENoVinculoNaoGravaNadaERepetirConclui() throws Exception {
        String antes = coluna("SELECT COUNT(*) FROM importacao_nfe");
        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(cadastroClient.buscarProdutoPorGtin(anyString())).thenAnswer(c -> {
            emTransacao.set(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_CADASTRO);
        });
        assertThat(chamar(upload(NfeSintetica.xml(61))).getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(emTransacao).isFalse();
        assertThat(coluna("SELECT COUNT(*) FROM importacao_nfe")).isEqualTo(antes);

        org.mockito.Mockito.doReturn(Optional.empty()).when(cadastroClient).buscarProdutoPorGtin(anyString());
        long id = importacaoPronta(61);
        String item = coluna("SELECT MIN(id) FROM importacao_nfe_item WHERE importacao_id = ?", id);
        org.mockito.Mockito.doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_CADASTRO))
                .when(cadastroClient).buscarProduto(100L);
        var vinculo = json(put("/api/v1/importacoes-nfe/" + id + "/itens/" + item), "{\"produtoId\":100,\"fatorConversao\":1}");
        assertThat(chamar(vinculo).getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(coluna("SELECT produto_id FROM importacao_nfe_item WHERE id = ?", item)).isNull();
    }

    @Test
    void confirmarDaEntradaPorLoteGeraTitulosLembraDeParaEEstorna() throws Exception {
        long id = importacaoPronta(20);
        assertThat(ok(confirmar(id, CONFIRMAR))).contains("\"situacao\":\"CONFIRMADA\"");

        var movimentos = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient, times(3)).registrarEntrada(movimentos.capture());
        // caixa: 12 + 12 un nos dois lotes; custo (100 + 4 de IPI + 8,33 de frete) / 24
        assertThat(movimentos.getAllValues().getFirst().quantidade()).isEqualByComparingTo("12");
        assertThat(movimentos.getAllValues().getFirst().loteId()).isEqualTo(77L);
        assertThat(movimentos.getAllValues().getFirst().custoUnitario()).isEqualByComparingTo("4.680417");
        var titulos = ArgumentCaptor.forClass(GerarContasPagarNfeClientRequest.class);
        verify(financeiroClient).gerarContasPagarDeNfe(titulos.capture());
        assertThat(titulos.getValue().parcelas()).hasSize(2);
        verify(cadastroClient).atualizarPrecoCompra(org.mockito.ArgumentMatchers.eq(200L), any(), any());

        assertThat(chamar(confirmar(id, CONFIRMAR)).getResponse().getStatus()).isEqualTo(409);
        assertThat(chamar(upload(NfeSintetica.xml(20))).getResponse().getStatus()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM de_para_fornecedor_produto WHERE fornecedor_id = 5",
                Integer.class)).isEqualTo(2);

        assertThat(ok(post("/api/v1/importacoes-nfe/" + id + "/estornar"))).contains("\"situacao\":\"ESTORNADA\"");
        verify(estoqueClient, times(3)).registrarSaida(any());
        verify(financeiroClient).estornarContasDeNfe(id);
        // reimportada, vem pronta pelo de-para
        assertThat(ok(upload(NfeSintetica.xml(20)))).contains("\"vinculo\":\"DE_PARA\"", "\"situacao\":\"PENDENTE\"");
    }

    @Test
    void falhaNoFinanceiroCompensaOEstoqueEMantemPendente() throws Exception {
        long id = importacaoPronta(21);
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "fora do ar"))
                .when(financeiroClient).gerarContasPagarDeNfe(any());

        assertThat(chamar(confirmar(id, CONFIRMAR)).getResponse().getStatus()).isEqualTo(502);

        verify(estoqueClient, times(3)).registrarSaida(any());
        assertThat(coluna("SELECT situacao FROM importacao_nfe WHERE id = ?", id)).isEqualTo("PENDENTE");
        assertThat(coluna("SELECT situacao FROM saga_execucao WHERE referencia_tipo = 'IMPORTACAO_NFE' AND referencia_id = ?",
                id)).contains("COMPENSAD");
    }

    @Test
    void pedidoVinculadoExigeAceiteDasDivergenciasERecebeSemCobrarEmDobro() throws Exception {
        long pedido = pedidoEnviado();
        long id = importacaoPronta(22);
        String conferida = ok(json(put("/api/v1/importacoes-nfe/" + id + "/pedido"), "{\"pedidoId\":" + pedido + "}"));
        assertThat(conferida).contains("ITEM_FORA_DO_PEDIDO", "\"PRECO\"");

        assertThat(chamar(confirmar(id, CONFIRMAR)).getResponse().getStatus()).isEqualTo(422);
        verify(estoqueClient, never()).registrarEntrada(any());

        ok(confirmar(id, CONFIRMAR.replace("}", ",\"aceitarDivergencias\":true}")));
        assertThat(coluna("SELECT situacao FROM pedido_compra WHERE id = ?", pedido)).isEqualTo("RECEBIDO_TOTAL");
        // os títulos vêm só da nota, nunca também do pedido
        verify(financeiroClient, never()).gerarContasPagar(any());

        ok(post("/api/v1/importacoes-nfe/" + id + "/estornar"));
        assertThat(coluna("SELECT situacao FROM pedido_compra WHERE id = ?", pedido)).isEqualTo("ENVIADO");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM recebimento_compra WHERE pedido_id = ?", Integer.class, pedido))
                .isZero();
    }

    @Test
    void produtoComLoteObrigatorioSoEntraDepoisDeInformarOLote() throws Exception {
        when(cadastroClient.buscarProduto(anyLong())).thenAnswer(c -> new CadastroClient.Produto(
                c.getArgument(0), "Controlado", null, java.util.List.of(), true, true));
        String previa = ok(upload(NfeSintetica.xml(23)));
        long id = numero(previa, "^\\{\"id\":(\\d+)");
        assertThat(chamar(confirmar(id, CONFIRMAR)).getResponse().getContentAsString()).contains("NFE_LOTE_OBRIGATORIO");

        var itens = jdbc.queryForList("SELECT id, quantidade FROM importacao_nfe_item WHERE importacao_id = ?", id);
        for (var item : itens) {
            ok(json(put("/api/v1/importacoes-nfe/" + id + "/itens/" + item.get("id") + "/lotes"),
                    "{\"lotes\":[{\"codigo\":\"L1\",\"quantidade\":" + item.get("quantidade")
                            + ",\"dataValidade\":\"2027-01-01\"}]}"));
        }
        assertThat(ok(confirmar(id, CONFIRMAR))).contains("\"situacao\":\"CONFIRMADA\"");
    }

    @Test
    void confirmacaoEmAndamentoBarraOutraEFalhaNoEstoqueDesfazPelaChave() throws Exception {
        long id = importacaoPronta(30);
        var noEstoque = new java.util.concurrent.CountDownLatch(1);
        var liberar = new java.util.concurrent.CountDownLatch(1);
        org.mockito.Mockito.doAnswer(c -> {
            noEstoque.countDown();
            assertThat(liberar.await(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_ESTOQUE, "sem resposta");
        }).when(estoqueClient).registrarEntrada(any());
        org.mockito.Mockito.clearInvocations(estoqueClient);

        var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        var primeira = pool.submit(() -> chamar(confirmar(id, CONFIRMAR)).getResponse().getStatus());
        try {
            assertThat(noEstoque.await(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(chamar(confirmar(id, CONFIRMAR)).getResponse().getStatus()).isEqualTo(409);
            assertThat(chamar(post("/api/v1/importacoes-nfe/" + id + "/revincular")).getResponse().getStatus())
                    .isEqualTo(409);
        } finally {
            liberar.countDown();
        }
        assertThat(primeira.get()).isEqualTo(502);
        pool.shutdown();

        var entrada = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        var saida = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient).registrarEntrada(entrada.capture());
        verify(estoqueClient).registrarSaida(saida.capture());
        assertThat(saida.getValue().chaveDesfeita()).isEqualTo(entrada.getValue().chaveIdempotencia());
        assertThat(saida.getValue().somenteSeAplicada()).isTrue();
        assertThat(coluna("SELECT situacao FROM importacao_nfe WHERE id = ? AND processando_desde IS NULL", id))
                .isEqualTo("PENDENTE");
    }

    @Test
    void estornoRecusadoPeloFinanceiroDevolveOEstoqueComAsChavesDaEntrada() throws Exception {
        long id = importacaoPronta(31);
        org.mockito.Mockito.clearInvocations(estoqueClient);
        ok(confirmar(id, CONFIRMAR));
        var entradas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient, times(3)).registrarEntrada(entradas.capture());
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "parcela paga"))
                .when(financeiroClient).estornarContasDeNfe(id);
        org.mockito.Mockito.clearInvocations(estoqueClient);

        assertThat(chamar(post("/api/v1/importacoes-nfe/" + id + "/estornar")).getResponse().getStatus()).isEqualTo(502);

        var saidas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        var repostas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient, times(3)).registrarSaida(saidas.capture());
        verify(estoqueClient, times(3)).registrarEntrada(repostas.capture());
        var chaves = entradas.getAllValues().stream().map(EstoqueMovimentoClientRequest::chaveIdempotencia).toList();
        assertThat(saidas.getAllValues()).extracting(EstoqueMovimentoClientRequest::chaveDesfeita)
                .containsExactlyElementsOf(chaves);
        assertThat(repostas.getAllValues()).extracting(EstoqueMovimentoClientRequest::chaveIdempotencia)
                .containsExactlyInAnyOrderElementsOf(chaves);
        assertThat(coluna("SELECT situacao FROM importacao_nfe WHERE id = ? AND processando_desde IS NULL", id))
                .isEqualTo("CONFIRMADA");
    }

    private static long numero(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertThat(m.find()).as("%s em %s", regex, json).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void previaCasaPorGtinComFatorEPermiteVinculoManual() throws Exception {
        String previa = ok(upload(NfeSintetica.xml(10)));
        long id = numero(previa, "^\\{\"id\":(\\d+)");
        // caixa: achada pelo GTIN da unidade tributável, fator 12; 2 CX = 24 un
        assertThat(previa).containsPattern("\"produtoId\":100,\"fatorConversao\":12(\\.0+)?,\"vinculo\":\"GTIN\"")
                .containsPattern("\"quantidadeEstoque\":24(\\.0+)?,")
                .contains("\"fornecedorId\":5", "\"situacao\":\"PENDENTE\"");
        // reenviar o mesmo arquivo devolve a mesma prévia, sem duplicar
        assertThat(numero(ok(upload(NfeSintetica.xml(10))), "^\\{\"id\":(\\d+)")).isEqualTo(id);

        long itemId = jdbc.queryForObject("SELECT id FROM importacao_nfe_item WHERE importacao_id = ? AND numero_item = 2",
                Long.class, id);
        String vinculada = ok(json(put("/api/v1/importacoes-nfe/" + id + "/itens/" + itemId),
                "{\"produtoId\":300,\"fatorConversao\":2}"));
        assertThat(vinculada).containsPattern("\"produtoId\":300,\"fatorConversao\":2(\\.0+)?,\"vinculo\":\"MANUAL\"");
        assertThat(ok(post("/api/v1/importacoes-nfe/" + id + "/revincular"))).contains("\"produtoId\":300");
        assertThat(ok(get("/api/v1/importacoes-nfe").param("busca", NfeSintetica.chave(10)))).contains("\"totalRegistros\":1");
    }

    @Test
    void recusaNotaDeOutraEmpresaECancelada() throws Exception {
        assertThat(chamar(upload(NfeSintetica.xml(11).replace(NfeSintetica.CNPJ_EMPRESA, "33333333000191")))
                .getResponse().getStatus()).isEqualTo(422);
        when(fiscalClient.situacaoPorChave(anyLong(), anyString())).thenReturn(Optional.of("CANCELADA"));
        assertThat(chamar(upload(NfeSintetica.xml(12))).getResponse().getStatus()).isEqualTo(422);
    }
}
