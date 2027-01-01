package br.com.cactusdigital.erp.estoque.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.LoteRequest;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.service.ControleProdutoService;
import br.com.cactusdigital.erp.estoque.service.EstoqueMovimentoService;
import br.com.cactusdigital.erp.estoque.service.LoteService;
import java.time.LocalDate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import br.com.cactusdigital.erp.common.domain.Situacao;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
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
        registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> "false");
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ControleProdutoService controles;
    @Autowired EstoqueMovimentoService movimentos;
    @Autowired LoteService lotes;
    MockMvc mvc;
    long depositoId;

    @BeforeEach
    void preparar() {
        when(controles.consultar(anyLong())).thenReturn(new ControleProdutoService.Controle(false, false, false));
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        depositoId = jdbc.queryForObject("SELECT id FROM deposito WHERE empresa_id = 1 ORDER BY id LIMIT 1", Long.class);
    }

    @Autowired br.com.cactusdigital.erp.estoque.service.TransformacaoEstoqueService transformacoes;
    @Autowired br.com.cactusdigital.erp.estoque.service.FechamentoEstoqueService fechamentos;

    @Autowired br.com.cactusdigital.erp.estoque.service.RequisicaoConsumoService requisicoes;

    @Autowired br.com.cactusdigital.erp.estoque.service.DepositoService depositos;

    @Test
    void transferenciaComVariosItensAndaComoUmDocumentoENaoEnviaPelaMetade() {
        long destino = depositos.criar(new br.com.cactusdigital.erp.estoque.dto.DepositoRequest(1L, "LOJA-T", "Loja de teste",
                br.com.cactusdigital.erp.estoque.entity.TipoDeposito.values()[0], Situacao.ATIVO)).id();
        when(controles.nome(7702L)).thenReturn("Café");
        for (long produto : new long[] {7701L, 7702L}) {
            movimentos.registrar(new EstoqueMovimentoRequest(produto, depositoId, null, null, TipoMovimentoEstoque.ENTRADA,
                    null, BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        }
        var linhas = transferencias.criarDocumento(new br.com.cactusdigital.erp.estoque.dto.TransferenciaDocumentoRequest(
                depositoId, destino, null, List.of(
                        new br.com.cactusdigital.erp.estoque.dto.TransferenciaDocumentoRequest.Item(7701L, null, BigDecimal.TEN),
                        new br.com.cactusdigital.erp.estoque.dto.TransferenciaDocumentoRequest.Item(7702L, null,
                                new BigDecimal("11")))));
        long documento = linhas.getFirst().id();
        assertThat(linhas).extracting(l -> l.documentoId()).containsExactly(documento, documento);
        var acao = br.com.cactusdigital.erp.estoque.service.TransferenciaEstoqueService.AcaoDocumento.APROVAR;
        transferencias.avancarDocumento(documento, acao, 1L);

        assertThatThrownBy(() -> transferencias.avancarDocumento(documento,
                br.com.cactusdigital.erp.estoque.service.TransferenciaEstoqueService.AcaoDocumento.SEPARAR, 1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Café");
        assertThat(coluna("quantidade_reservada", 7701L)).isEqualByComparingTo("0");
        assertThat(transferencias.disponivel(7702L, depositoId).disponivel()).isEqualByComparingTo("10");
    }

    @Test
    void consumoInternoSoBaixaNoAtendimentoESomaPorCentroDeCusto() {
        movimentos.registrar(new EstoqueMovimentoRequest(950L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, new BigDecimal("3"), OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        var pedido = requisicoes.solicitar(new br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoRequest(depositoId, 7L,
                "Limpeza", null, List.of(new br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoRequest.Item(950L,
                        new BigDecimal("4")))));
        assertThat(coluna("quantidade", 950L)).isEqualByComparingTo("10");
        assertThat(requisicoes.atender(pedido.id(), 1L).custoTotal()).isEqualByComparingTo("12");
        assertThat(coluna("quantidade", 950L)).isEqualByComparingTo("6");
        assertThatThrownBy(() -> requisicoes.atender(pedido.id(), 1L)).hasMessageContaining("atendida");
        assertThat(requisicoes.resumo(1L, LocalDate.now().minusDays(1), LocalDate.now().plusDays(1))).singleElement()
                .satisfies(c -> assertThat(c.custoTotal()).isEqualByComparingTo("12"));
    }

    @Test
    void periodoFechadoRecusaEstornoDeLancamentoDele() {
        movimentos.registrar(new EstoqueMovimentoRequest(940L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, 9400L, null, null), 1L);
        jdbc.update("UPDATE estoque_movimento SET data_movimento = data_movimento - INTERVAL 40 DAY WHERE produto_id = 940");
        var ontem = LocalDate.now().minusDays(1);
        fechamentos.fechar(new br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueRequest(1L, ontem, null));
        var estorno = new EstoqueMovimentoRequest(940L, depositoId, null, null, TipoMovimentoEstoque.SAIDA, null,
                BigDecimal.TEN, null, OrigemMovimentoEstoque.ESTORNO_COMPRA, 9400L, null, null);
        assertThatThrownBy(() -> movimentos.registrar(estorno, 1L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("fechado");
        fechamentos.fechar(new br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueRequest(1L, null, "reabre"));
        movimentos.registrar(estorno, 1L);
    }

    @Test
    void desmontagemLevaOCustoAosDestinosEDesfazTudoSeFaltarSaldo() {
        movimentos.registrar(new EstoqueMovimentoRequest(920L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                new BigDecimal("2"), new BigDecimal("100"), OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        var feita = transformacoes.transformar(desmontar("2", "60", "40"), 1L);
        assertThat(feita.custoTotal()).isEqualByComparingTo("200");
        assertThat(coluna("quantidade", 920L)).isEqualByComparingTo("0");
        assertThat(coluna("custo_medio_ponderado", 921L)).isEqualByComparingTo("20");
        assertThat(coluna("custo_medio_ponderado", 922L)).isEqualByComparingTo("16");

        assertThatThrownBy(() -> transformacoes.transformar(desmontar("1", "60", "40"), 1L))
                .isInstanceOf(BusinessException.class);
        assertThat(coluna("quantidade", 921L)).isEqualByComparingTo("6");
        assertThatThrownBy(() -> transformacoes.transformar(desmontar("1", "60", "30"), 1L))
                .hasMessageContaining("somando 100");
    }

    private br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest desmontar(String qtd, String p1, String p2) {
        return new br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest(depositoId, 920L, new BigDecimal(qtd), List.of(
                new br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest.Item(921L, new BigDecimal("6"), new BigDecimal(p1)),
                new br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest.Item(922L, new BigDecimal("5"), new BigDecimal(p2))), null);
    }

    @Test
    void chaveDeIdempotenciaNaoBaixaDeNovoELiberaDepoisDoEstorno() {
        movimentos.registrar(new EstoqueMovimentoRequest(970L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        var baixa = chaveado(TipoMovimentoEstoque.SAIDA, OrigemMovimentoEstoque.VENDA, "V:970", "E:970", false);
        var desfaz = chaveado(TipoMovimentoEstoque.ENTRADA, OrigemMovimentoEstoque.ESTORNO_VENDA, "E:970", "V:970", true);

        movimentos.registrar(desfaz, 1L); // nada foi baixado: não devolve nem bloqueia o que vier depois
        assertThat(coluna("quantidade", 970L)).isEqualByComparingTo("10");
        movimentos.registrar(baixa, 1L);
        movimentos.registrar(baixa, 1L);
        assertThat(coluna("quantidade", 970L)).isEqualByComparingTo("7");
        movimentos.registrar(desfaz, 1L);
        movimentos.registrar(desfaz, 1L);
        assertThat(coluna("quantidade", 970L)).isEqualByComparingTo("10");
        movimentos.registrar(baixa, 1L);
        assertThat(coluna("quantidade", 970L)).isEqualByComparingTo("7");
    }

    private EstoqueMovimentoRequest chaveado(TipoMovimentoEstoque tipo, OrigemMovimentoEstoque origem, String chave,
            String desfeita, boolean somenteSeAplicada) {
        return new EstoqueMovimentoRequest(970L, depositoId, null, null, tipo, null, new BigDecimal("3"), null, origem,
                9700L, null, null, null, null, chave, desfeita, somenteSeAplicada);
    }

    @Autowired br.com.cactusdigital.erp.estoque.service.InventarioFisicoService inventarios;

    @Test
    void segundoInventarioDosMesmosProdutosERecusadoAteOPrimeiroFechar() {
        registrar(981L, TipoMovimentoEstoque.ENTRADA, null, "5", OrigemMovimentoEstoque.COMPRA, null);
        var abrir = new br.com.cactusdigital.erp.estoque.dto.InventarioFisicoAbrirRequest(1L, depositoId,
                br.com.cactusdigital.erp.estoque.entity.TipoInventario.POR_SALDO, null, null, null,
                java.util.List.of(981L));
        long primeiro = inventarios.abrir(abrir, 1L).id();

        assertThatThrownBy(() -> inventarios.abrir(abrir, 1L))
                .isInstanceOf(br.com.cactusdigital.erp.common.exception.ConflictException.class)
                .hasMessageContaining("#" + primeiro);
        inventarios.cancelar(primeiro);
        inventarios.cancelar(inventarios.abrir(abrir, 1L).id());
    }

    private br.com.cactusdigital.erp.estoque.dto.InventarioFisicoResponse abrirInventarioDe(long produto) {
        return inventarios.abrir(new br.com.cactusdigital.erp.estoque.dto.InventarioFisicoAbrirRequest(1L, depositoId,
                br.com.cactusdigital.erp.estoque.entity.TipoInventario.POR_SALDO, null, null, null,
                java.util.List.of(produto)), 1L);
    }

    private void contar(long inventario, long item, String quantidade, java.time.Instant em) {
        inventarios.lancarContagem(inventario, item, new br.com.cactusdigital.erp.estoque.dto.InventarioFisicoContagemRequest(
                new BigDecimal(quantidade), em), 1L);
    }

    @Test
    void movimentoEntreAberturaContagemEFinalizacaoNaoViraAjuste() {
        registrar(982L, TipoMovimentoEstoque.ENTRADA, null, "10", OrigemMovimentoEstoque.COMPRA, null);
        var inventario = abrirInventarioDe(982L);
        long item = inventario.itens().getFirst().id();
        registrar(982L, TipoMovimentoEstoque.SAIDA, null, "3", OrigemMovimentoEstoque.VENDA, 9821L);
        java.time.Instant leitura = java.time.Instant.now();
        registrar(982L, TipoMovimentoEstoque.SAIDA, null, "2", OrigemMovimentoEstoque.VENDA, 9822L);
        // contou 6 quando o sistema tinha 7 (falta 1); o envio atrasado (coletor sem rede) usa a hora da leitura
        contar(inventario.id(), item, "6", leitura);
        assertThat(inventarios.buscarPorId(inventario.id()).itens().getFirst().quantidadeDivergencia())
                .isEqualByComparingTo("-1");
        registrar(982L, TipoMovimentoEstoque.ENTRADA, null, "4", OrigemMovimentoEstoque.COMPRA, null);
        inventarios.finalizar(inventario.id(), 1L);
        assertThat(saldo(982, "quantidade")).isEqualByComparingTo("8"); // 10-3-2+4-1
    }

    @Test
    void inventarioContaPorLoteEOResto() {
        long a = lote(983L, "A", LocalDate.now().plusDays(10));
        long b = lote(983L, "B", LocalDate.now().plusDays(90));
        registrar(983L, TipoMovimentoEstoque.ENTRADA, a, "5", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);
        registrar(983L, TipoMovimentoEstoque.ENTRADA, null, "2", OrigemMovimentoEstoque.COMPRA, null);
        var inventario = abrirInventarioDe(983L);
        assertThat(inventario.itens()).extracting(i -> i.loteId()).containsExactly(a, null);
        long itemA = inventario.itens().get(0).id();
        long resto = inventario.itens().get(1).id();
        long itemB = inventarios.incluirItem(inventario.id(),
                new br.com.cactusdigital.erp.estoque.dto.InventarioFisicoItemRequest(983L, b)).itens().stream()
                .filter(i -> Long.valueOf(b).equals(i.loteId())).findFirst().orElseThrow().id();

        contar(inventario.id(), itemA, "3", null);
        contar(inventario.id(), itemB, "4", null);
        contar(inventario.id(), resto, "0", null);
        inventarios.finalizar(inventario.id(), 1L);

        assertThat(saldoLote(a)).isEqualByComparingTo("3");
        assertThat(saldoLote(b)).isEqualByComparingTo("4");
        assertThat(saldo(983, "quantidade")).isEqualByComparingTo("7"); // a falta sem lote não saiu dos lotes
    }

    @Test
    void transferenciaDeLoteEscolhidoRecusaMaisQueOSaldoDoLote() {
        jdbc.update("""
                INSERT INTO deposito (empresa_id, codigo, nome, tipo, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
                VALUES (1, 'LOTE-IT', 'Depósito lote', 'FILIAL', 'A', NOW(6), NOW(6), 'it', 'it')
                """);
        long destino = jdbc.queryForObject("SELECT id FROM deposito WHERE codigo = 'LOTE-IT'", Long.class);
        long cedo = lote(984L, "CEDO", LocalDate.now().plusDays(10));
        long tarde = lote(984L, "TARDE", LocalDate.now().plusDays(90));
        registrar(984L, TipoMovimentoEstoque.ENTRADA, cedo, "5", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);
        registrar(984L, TipoMovimentoEstoque.ENTRADA, tarde, "2", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);

        assertThatThrownBy(() -> transferencias.criar(new br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueRequest(
                984L, depositoId, destino, tarde, new BigDecimal("3"), null)))
                .hasMessageContaining("lote TARDE");
        long id = transferencias.criar(new br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueRequest(
                984L, depositoId, destino, tarde, new BigDecimal("2"), null)).id();
        transferencias.aprovar(id, 1L);
        transferencias.separar(id, 1L);
        transferencias.enviar(id, 1L);
        transferencias.receber(id, null, 1L);

        assertThat(saldoLote(cedo)).isEqualByComparingTo("5");
        assertThat(jdbc.queryForObject("SELECT quantidade FROM saldo_estoque_lote WHERE lote_id = ? AND deposito_id = ?",
                BigDecimal.class, tarde, destino)).isEqualByComparingTo("2");
    }

    @Autowired br.com.cactusdigital.erp.estoque.service.TransferenciaEstoqueService transferencias;

    private BigDecimal coluna(String nome, long produto) {
        return jdbc.queryForObject("SELECT " + nome + " FROM saldo_estoque WHERE produto_id = ? AND deposito_id = ?",
                BigDecimal.class, produto, depositoId);
    }

    @Test
    void saidaSemLoteBaixaFefoEEstornoDevolveAosMesmosLotes() {
        long tarde = lote(900L, "TARDE", LocalDate.now().plusDays(90));
        long cedo = lote(900L, "CEDO", LocalDate.now().plusDays(10));
        registrar(900L, TipoMovimentoEstoque.ENTRADA, tarde, "5", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);
        registrar(900L, TipoMovimentoEstoque.ENTRADA, cedo, "3", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);

        registrar(900L, TipoMovimentoEstoque.SAIDA, null, "4", OrigemMovimentoEstoque.VENDA, 77L);
        assertThat(saldoLote(cedo)).isEqualByComparingTo("0");
        assertThat(saldoLote(tarde)).isEqualByComparingTo("4");

        registrar(900L, TipoMovimentoEstoque.ENTRADA, null, "4", OrigemMovimentoEstoque.ESTORNO_VENDA, 77L);
        assertThat(saldoLote(cedo)).isEqualByComparingTo("3");
        assertThat(saldoLote(tarde)).isEqualByComparingTo("5");
    }

    @Test
    void consultaDeVencimentoTrazSaldoPorLoteESoMostraValorComPermissaoDeCusto() throws Exception {
        long lote = lote(905L, "VENCE", LocalDate.now().plusDays(5));
        registrar(905L, TipoMovimentoEstoque.ENTRADA, lote, "2", OrigemMovimentoEstoque.AJUSTE_MANUAL, null);
        var url = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/lotes/vencimento?empresaId=1&dias=7&size=500")
                .with(jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR")));
        assertThat(mvc.perform(url).andReturn().getResponse().getContentAsString())
                .contains("\"codigo\":\"VENCE\"", "\"diasParaVencer\":5", "\"valorEmRisco\":null");
        var comCusto = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/lotes/vencimento?empresaId=1&dias=7&size=500")
                .with(jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"),
                        new SimpleGrantedAuthority("CUSTO_CONSULTAR")));
        assertThat(mvc.perform(comCusto).andReturn().getResponse().getContentAsString())
                .doesNotContain("\"valorEmRisco\":null");
    }

    @Test
    void produtoControladoExigeLoteNaEntradaManual() {
        when(controles.consultar(901L)).thenReturn(new ControleProdutoService.Controle(true, false, false));
        assertThatThrownBy(() -> registrar(901L, TipoMovimentoEstoque.ENTRADA, null, "1", OrigemMovimentoEstoque.AJUSTE_MANUAL, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> registrar(901L, TipoMovimentoEstoque.ENTRADA, null, "1", OrigemMovimentoEstoque.PRODUCAO_ENTRADA, 1L))
                .isInstanceOf(BusinessException.class);
    }

    private long lote(long produtoId, String codigo, LocalDate validade) {
        return lotes.criar(new LoteRequest(produtoId, codigo, null, validade, Situacao.ATIVO)).id();
    }

    private void registrar(long produtoId, TipoMovimentoEstoque tipo, Long loteId, String quantidade,
            OrigemMovimentoEstoque origem, Long origemId) {
        movimentos.registrar(new EstoqueMovimentoRequest(produtoId, depositoId, loteId, null, tipo, null,
                new BigDecimal(quantidade), null, origem, origemId, null, null), 1L);
    }

    private BigDecimal saldoLote(long loteId) {
        return jdbc.queryForObject("SELECT quantidade FROM saldo_estoque_lote WHERE lote_id = ?", BigDecimal.class, loteId);
    }

    private static RequestPostProcessor movimentador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(new SimpleGrantedAuthority("ESTOQUE_MOVIMENTAR"));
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
    void custoMedioDaEmpresaIgnoraProdutoSemCusto() throws Exception {
        assertThat(enviar(movimento(8301, "ENTRADA", "10", "2.00"))).isEqualTo(201);
        assertThat(enviar(movimento(8301, "ENTRADA", "10", "4.00"))).isEqualTo(201);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/saldos/custo-medio")
                        .param("empresaId", "1").param("produtoIds", "8301,8399")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"),
                                new SimpleGrantedAuthority("CUSTO_CONSULTAR"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.length()").value(1))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].custoMedio").value(3.0));

        for (String url : new String[] {"/api/v1/saldos/custo-medio?empresaId=1&produtoIds=8301", "/api/v1/saldos?produtoId=8301",
                "/api/v1/movimentos?produtoId=8301"}) {
            assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                            .with(jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"))))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                    .containsPattern("\"custo(Medio|MedioPonderado|Unitario)\":null");
        }
    }

    @Test
    void saldosAlteradosListamSoOQueMudouDesdeOCursor() throws Exception {
        assertThat(enviar(movimento(8201, "ENTRADA", "10", "1.00"))).isEqualTo(201);
        String desdeAgora = jdbc.queryForObject("SELECT DATE_FORMAT(DATE_ADD(NOW(6), INTERVAL 2 SECOND), '%Y-%m-%dT%H:%i:%s.%fZ')", String.class);
        assertThat(enviar(movimento(8202, "ENTRADA", "7", "1.00"))).isEqualTo(201);
        // força a mudança do 8202 para depois do cursor e a do 8201 para antes
        jdbc.update("UPDATE saldo_estoque SET data_atualizacao = DATE_ADD(NOW(6), INTERVAL 5 SECOND) WHERE produto_id = 8202");
        jdbc.update("UPDATE saldo_estoque SET data_atualizacao = DATE_SUB(NOW(6), INTERVAL 5 MINUTE) WHERE produto_id = 8201");

        RequestPostProcessor consulta = jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"));
        String corpo = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/saldos/alterados?empresaId=1&desde=" + desdeAgora).with(consulta))
                .andReturn().getResponse().getContentAsString();
        assertThat(corpo).contains("\"produtoId\":8202", "\"quantidadeTotal\":7").doesNotContain("\"produtoId\":8201");

        String completo = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/saldos/alterados?empresaId=1").with(consulta))
                .andReturn().getResponse().getContentAsString();
        assertThat(completo).contains("\"produtoId\":8201", "\"produtoId\":8202");
    }

    @Test
    void insightsSugeremReposicaoDeQuemVaiAcabarEApontamEstoqueParado() throws Exception {
        // giro: 70 recebidas, 60 vendidas (1/dia no histórico de 60), sobram 10 -> cobre 10 dias
        assertThat(enviar(movimento(8101, "ENTRADA", "70", "2.00"))).isEqualTo(201);
        assertThat(enviar(movimento(8101, "SAIDA", "60", "0"))).isEqualTo(201);
        // parado: entrou há 100 dias e nunca saiu
        assertThat(enviar(movimento(8102, "ENTRADA", "5", "4.00"))).isEqualTo(201);
        jdbc.update("UPDATE estoque_movimento SET data_movimento = DATE_SUB(NOW(6), INTERVAL 100 DAY) WHERE produto_id = 8102");

        RequestPostProcessor consulta = jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"));
        String reposicao = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/insights/reposicao?empresaId=1&limite=500").with(consulta))
                .andReturn().getResponse().getContentAsString();
        assertThat(reposicao).contains("\"produtoId\":8101", "\"quantidadeSugerida\":27", "\"urgencia\":\"ATENCAO\"")
                .doesNotContain("\"produtoId\":8102");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/insights/ruptura?empresaId=1").with(consulta))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        String parados = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/insights/estoque-parado?empresaId=1&limite=500").with(consulta))
                .andReturn().getResponse().getContentAsString();
        assertThat(parados).contains("\"produtoId\":8102", "\"valorImobilizado\":null", "\"sugestao\":\"DEVOLUCAO\"")
                .doesNotContain("\"produtoId\":8101");
    }

    @Test
    void insightsApontamSaldoNegativoPorDeposito() throws Exception {
        assertThat(enviar(movimento(8103, "ENTRADA", "1", "2.00"))).isEqualTo(201);
        jdbc.update("UPDATE saldo_estoque SET quantidade = -3 WHERE produto_id = 8103");

        String negativos = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/insights/estoque-negativo?empresaId=1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"))))
                .andReturn().getResponse().getContentAsString();

        assertThat(negativos).contains("\"produtoId\":8103", "\"quantidade\":-3");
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

    private static RequestPostProcessor transferidor() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(new SimpleGrantedAuthority("ESTOQUE_TRANSFERIR"));
    }

    private int emParalelo(int threads, String url) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post(url).with(transferidor())).andReturn().getResponse().getStatus();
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
        return aceitas;
    }

    @Test
    void enviarEReceberATransferenciaEmParaleloMoveOEstoqueUmaVezSo() throws Exception {
        jdbc.update("""
                INSERT INTO deposito (empresa_id, codigo, nome, tipo, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
                VALUES (1, 'SECUND-IT', 'Depósito IT', 'FILIAL', 'A', NOW(6), NOW(6), 'it', 'it')
                """);
        long destino = jdbc.queryForObject("SELECT id FROM deposito WHERE codigo = 'SECUND-IT'", Long.class);
        assertThat(enviar(movimento(8100, "ENTRADA", "10", "4.00"))).isEqualTo(201);

        String corpo = "{\"produtoId\":8100,\"depositoOrigemId\":%d,\"depositoDestinoId\":%d,\"quantidade\":10}"
                .formatted(depositoId, destino);
        String resposta = mvc.perform(post("/api/v1/transferencias").with(transferidor())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"id\":(\\d+)").matcher(resposta);
        assertThat(m.find()).isTrue();
        String id = m.group(1);

        for (String passo : new String[] {"aprovar", "separar"}) {
            mvc.perform(post("/api/v1/transferencias/" + id + "/" + passo).with(transferidor()))
                    .andExpect(status().isOk());
        }

        assertThat(saldo(8100, "quantidade_reservada")).as("reserva após separar").isEqualByComparingTo("10");

        assertThat(emParalelo(5, "/api/v1/transferencias/" + id + "/enviar")).as("envios aceitos").isEqualTo(1);
        assertThat(saldo(8100, "quantidade")).as("origem após envio").isEqualByComparingTo("0");
        assertThat(saldo(8100, "quantidade_reservada")).as("reserva consumida").isEqualByComparingTo("0");

        assertThat(emParalelo(5, "/api/v1/transferencias/" + id + "/receber")).as("recebimentos aceitos").isEqualTo(1);
        BigDecimal noDestino = jdbc.queryForObject(
                "SELECT quantidade FROM saldo_estoque WHERE produto_id = 8100 AND deposito_id = ?", BigDecimal.class, destino);
        assertThat(noDestino).as("destino após receber").isEqualByComparingTo("10");
    }

    @Test
    void finalizarOMesmoInventarioEmParaleloAjustaOEstoqueUmaVezSo() throws Exception {
        assertThat(enviar(movimento(8200, "ENTRADA", "10", "4.00"))).isEqualTo(201);
        var gestor = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("ESTOQUE_INVENTARIO_GERENCIAR"));

        String aberto = mvc.perform(post("/api/v1/inventarios").with(gestor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":1,\"depositoId\":%d,\"tipo\":\"POR_SALDO\"}".formatted(depositoId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"id\":(\\d+)").matcher(aberto);
        assertThat(m.find()).isTrue();
        String inventario = m.group(1);
        mvc.perform(post("/api/v1/inventarios/" + inventario + "/iniciar-contagem").with(gestor)).andExpect(status().isOk());

        // Conta todos os itens do inventário; o produto 8200 contado a menos (7 em vez de 10) gera ajuste de -3.
        List<Long> itens = jdbc.queryForList("SELECT id FROM inventario_fisico_item WHERE inventario_id = ?", Long.class,
                Long.parseLong(inventario));
        for (Long item : itens) {
            String quantidade = jdbc.queryForObject("SELECT produto_id FROM inventario_fisico_item WHERE id = ?", Long.class, item) == 8200L
                    ? "7" : jdbc.queryForObject("SELECT quantidade_sistema FROM inventario_fisico_item WHERE id = ?", String.class, item);
            mvc.perform(put("/api/v1/inventarios/" + inventario + "/itens/" + item + "/contagem").with(gestor)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"quantidadeContada\":" + quantidade + "}"))
                    .andExpect(status().is2xxSuccessful());
        }

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/inventarios/" + inventario + "/finalizar").with(gestor))
                        .andReturn().getResponse().getStatus();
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

        assertThat(aceitas).as("finalizações aceitas").isEqualTo(1);
        assertThat(saldo(8200, "quantidade")).as("saldo após ajuste de -3").isEqualByComparingTo("7");
    }

    @Test
    void semAuthorityRetorna403() throws Exception {
        int codigo = mvc.perform(post(URL).with(jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)))
                        .contentType(MediaType.APPLICATION_JSON).content(movimento(8004, "ENTRADA", "1", "1")))
                .andExpect(status().isForbidden()).andReturn().getResponse().getStatus();
        assertThat(codigo).isEqualTo(403);
    }

    @Test
    void baixasDeKitsQueCompartilhamComponentesNaoTravamEntreSi() throws Exception {
        // Kits 8301 e 8302 têm os mesmos componentes (8310, 8311) cadastrados em ordem inversa.
        assertThat(enviar(movimento(8310, "ENTRADA", "50", "1.00"))).isEqualTo(201);
        assertThat(enviar(movimento(8311, "ENTRADA", "50", "1.00"))).isEqualTo(201);
        String ins = "INSERT INTO produto_kit_componente (produto_kit_id, produto_componente_id, quantidade, data_criacao, data_atualizacao) "
                + "VALUES (?, ?, 1, NOW(6), NOW(6))";
        jdbc.update(ins, 8301, 8310);
        jdbc.update(ins, 8301, 8311);
        jdbc.update(ins, 8302, 8311);
        jdbc.update(ins, 8302, 8310);

        int threads = 8;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> respostas = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) {
            long kit = i % 2 == 0 ? 8301 : 8302;
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/movimentos").with(movimentador())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saida(kit, "1", null)))
                        .andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (java.util.concurrent.Future<Integer> r : respostas) {
            assertThat(r.get()).as("venda de kit").isEqualTo(201);
        }
        pool.shutdown();
        assertThat(saldo(8310, "quantidade")).isEqualByComparingTo("42");
        assertThat(saldo(8311, "quantidade")).isEqualByComparingTo("42");
    }

    @Test
    void vendaBaixaInsumosDaFichaEEstornoDevolveOConsumido() throws Exception {
        assertThat(enviar(movimento(8421, "ENTRADA", "10", "2.00"))).isEqualTo(201);
        composicao("""
                {"componenteId":8421,"quantidade":0.5,"versao":1,"vigenciaInicio":"2020-01-01"}""");
        String venda = """
                {"produtoId":8420,"depositoId":%d,"tipoMovimento":"SAIDA","quantidade":4,"custoUnitario":30,
                 "origemTipo":"VENDA_ONLINE","origemId":991}""".formatted(depositoId);
        assertThat(enviar(venda)).isEqualTo(201);
        assertThat(enviar(venda)).isEqualTo(201);
        assertThat(saldo(8421, "quantidade")).isEqualByComparingTo("8");

        // a ficha muda depois da venda: o estorno devolve o que foi de fato consumido
        composicao("""
                {"componenteId":8421,"quantidade":3,"versao":2,"vigenciaInicio":"2020-01-01"}""");
        assertThat(enviar(venda.replace("SAIDA", "ENTRADA").replace("VENDA_ONLINE", "ESTORNO_VENDA_ONLINE"))).isEqualTo(201);
        assertThat(saldo(8421, "quantidade")).isEqualByComparingTo("10");
    }

    @Test
    void disponibilidadeDoMontadoSaiDosInsumos() throws Exception {
        assertThat(enviar(movimento(8431, "ENTRADA", "10", "1.00"))).isEqualTo(201);
        assertThat(enviar(movimento(8432, "ENTRADA", "9", "1.00"))).isEqualTo(201);
        long empresa = jdbc.queryForObject("select empresa_id from deposito where id = ?", Long.class, depositoId);
        String corpo = """
                {"empresaId":%d,"produtoId":8430,"itens":[
                 {"componenteId":8431,"quantidade":2,"versao":1,"vigenciaInicio":"2020-01-01"},
                 {"componenteId":8432,"quantidade":3,"versao":1,"vigenciaInicio":"2020-01-01"}]}""".formatted(empresa);
        mvc.perform(put("/api/v1/composicoes-venda").with(movimentador()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo)).andExpect(status().isNoContent());

        RequestPostProcessor consulta = jwt().authorities(new SimpleGrantedAuthority("ESTOQUE_CONSULTAR"));
        for (String url : new String[] {"/api/v1/saldos/produto/8430/deposito/" + depositoId,
                "/api/v1/saldos/agregado?montagem=true&produtoIds=8430&empresaId=" + empresa,
                "/api/v1/saldos/alterados?empresaId=" + empresa + "&tamanho=500"}) {
            assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                    .with(consulta)).andReturn().getResponse().getContentAsString())
                    .containsPattern("\\{[^}]*\"produtoId\":8430,[^}]*\"quantidadeDisponivel\":3(\\.0+)?[,}]");
        }
    }

    @Test
    void devolucaoDoPdvUsaAComposicaoDoItemVendido() throws Exception {
        composicao("""
                {"componenteId":8431,"quantidade":2,"versao":1,"vigenciaInicio":"2020-01-01"}""");
        movimentoPdv(TipoMovimentoEstoque.SAIDA, "3", OrigemMovimentoEstoque.VENDA_PDV);
        BigDecimal aposVenda = saldo(8431L);
        composicao("""
                {"componenteId":8432,"quantidade":5,"versao":2,"vigenciaInicio":"2020-01-01"}""");
        BigDecimal outro = saldo(8432L);
        movimentoPdv(TipoMovimentoEstoque.DEVOLUCAO, "1", OrigemMovimentoEstoque.DEVOLUCAO_PDV);
        assertThat(saldo(8431L)).isEqualByComparingTo(aposVenda.add(new BigDecimal("2")));
        assertThat(saldo(8432L)).isEqualByComparingTo(outro);
    }

    private void movimentoPdv(TipoMovimentoEstoque tipo, String quantidade, OrigemMovimentoEstoque origem) {
        movimentos.registrar(new EstoqueMovimentoRequest(8420L, depositoId, null, null, tipo, null,
                new BigDecimal(quantidade), null, origem, null, null, null), null, true, null, "1:PDV1:10");
    }

    private BigDecimal saldo(long produtoId) {
        return jdbc.queryForList("SELECT quantidade FROM saldo_estoque WHERE produto_id = ? AND deposito_id = ?",
                BigDecimal.class, produtoId, depositoId).stream().findFirst().orElse(BigDecimal.ZERO);
    }

    private void composicao(String itens) throws Exception {
        mvc.perform(put("/api/v1/composicoes-venda").with(movimentador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":%d,\"produtoId\":8420,\"itens\":[%s]}".formatted(
                                jdbc.queryForObject("select empresa_id from deposito where id = ?", Long.class, depositoId), itens)))
                .andExpect(status().isNoContent());
    }
    private void reservar(String origem, long produtoId, String quantidade, boolean parcial, int esperado) throws Exception {
        String corpo = """
                {"parcial":%s,"itens":[{"produtoId":%d,"depositoId":%d,"quantidade":%s}]}
                """.formatted(parcial, produtoId, depositoId, quantidade);
        mvc.perform(put("/api/v1/reservas/" + origem).with(movimentador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().is(esperado));
    }

    private String saida(long produtoId, String quantidade, Long vendaReserva) {
        return """
                {"produtoId":%d,"depositoId":%d,"tipoMovimento":"SAIDA","quantidade":%s,"origemTipo":"VENDA",
                 "reservaTipo":%s,"reservaOrigemId":%s}
                """.formatted(produtoId, depositoId, quantidade, vendaReserva == null ? null : "\"VENDA\"", vendaReserva);
    }

    @Test
    void reservaReduzODisponivelEEConsumidaPelaSaidaDaPropriaOrigem() throws Exception {
        assertThat(enviar(movimento(8401, "ENTRADA", "10", "1.00"))).isEqualTo(201);
        reservar("VENDA/1", 8401, "8", false, 200);
        reservar("VENDA/1", 8401, "8", false, 200);
        assertThat(saldo(8401, "quantidade_reservada")).isEqualByComparingTo("8");

        reservar("VENDA/2", 8401, "3", false, 422);
        assertThat(enviar(saida(8401, "3", null))).isEqualTo(422);

        assertThat(enviar(saida(8401, "8", 1L))).isEqualTo(201);
        assertThat(saldo(8401, "quantidade")).isEqualByComparingTo("2");
        assertThat(saldo(8401, "quantidade_reservada")).isEqualByComparingTo("0");
    }

    @Test
    void reservaParcialELiberacao() throws Exception {
        assertThat(enviar(movimento(8402, "ENTRADA", "5", "1.00"))).isEqualTo(201);
        reservar("ORDEM_PRODUCAO/7", 8402, "9", true, 200);
        assertThat(saldo(8402, "quantidade_reservada")).isEqualByComparingTo("5");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/v1/reservas/ORDEM_PRODUCAO/7").with(movimentador())).andExpect(status().isNoContent());
        assertThat(saldo(8402, "quantidade_reservada")).isEqualByComparingTo("0");
    }

    @Autowired br.com.cactusdigital.erp.estoque.service.CurvaAbcService curvaAbc;

    @Test
    void curvaAbcSomaNoBancoEUsaIndice() {
        jdbc.update("INSERT INTO estoque_movimento (produto_id, deposito_id, tipo_movimento, origem_tipo, quantidade, quantidade_anterior, quantidade_nova, custo_unitario, data_movimento, data_criacao, data_atualizacao) "
                + "VALUES (990001, ?, 'SAIDA', 'VENDA_PDV', 2, 0, 0, 10, NOW(6), NOW(6), NOW(6)), (990001, ?, 'SAIDA', 'VENDA_PDV', 1, 0, 0, 10, NOW(6), NOW(6), NOW(6)), (990002, ?, 'SAIDA', 'VENDA_PDV', 1, 0, 0, NULL, NOW(6), NOW(6), NOW(6))",
                depositoId, depositoId, depositoId);
        var itens = curvaAbc.calcular(depositoId, 30);
        assertThat(itens).filteredOn(i -> i.produtoId() == 990001L).singleElement()
                .satisfies(i -> assertThat(i.valorMovimentado()).isEqualByComparingTo("30"));
        System.out.println("EXPLAIN ficha: " + jdbc.queryForList("EXPLAIN SELECT * FROM estoque_movimento WHERE produto_id = 990001 "
                + "AND data_movimento >= '2000-01-01' ORDER BY data_movimento"));
    }

    @Test
    void produtoInativoNaoEntraPorAjusteManualMasSaidaEEstornoSeguem() {
        movimentos.registrar(new EstoqueMovimentoRequest(960L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        org.mockito.Mockito.doThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO))
                .when(controles).exigirAtivos(List.of(960L));

        assertThatThrownBy(() -> movimentos.registrar(new EstoqueMovimentoRequest(960L, depositoId, null, null,
                TipoMovimentoEstoque.ENTRADA, null, BigDecimal.ONE, BigDecimal.ONE, OrigemMovimentoEstoque.AJUSTE_MANUAL,
                null, null, null), 1L)).hasMessageContaining("inativo");
        movimentos.registrar(new EstoqueMovimentoRequest(960L, depositoId, null, null, TipoMovimentoEstoque.SAIDA, null,
                BigDecimal.ONE, null, OrigemMovimentoEstoque.AJUSTE_MANUAL, null, null, null), 1L);
        movimentos.registrar(new EstoqueMovimentoRequest(960L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.ONE, null, OrigemMovimentoEstoque.ESTORNO_VENDA, 9600L, null, null), 1L);

        assertThat(coluna("quantidade", 960L)).isEqualByComparingTo("10");
    }

    @Test
    void produtoExcluidoAindaPermiteSaidaManualParaZerarOSaldo() {
        movimentos.registrar(new EstoqueMovimentoRequest(961L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, null, null, null), 1L);
        when(controles.consultar(961L)).thenThrow(org.springframework.web.client.HttpClientErrorException.create(
                org.springframework.http.HttpStatus.NOT_FOUND, "", org.springframework.http.HttpHeaders.EMPTY, new byte[0], null));

        movimentos.registrar(new EstoqueMovimentoRequest(961L, depositoId, null, null, TipoMovimentoEstoque.SAIDA, null,
                BigDecimal.TEN, null, OrigemMovimentoEstoque.AJUSTE_MANUAL, null, null, null), 1L);

        assertThat(coluna("quantidade", 961L)).isEqualByComparingTo("0");
    }

    @Test
    void cadastroEConsultadoForaDaTransacaoEFalhaNaoLancaNada() {
        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(controles.consultar(962L)).thenAnswer(chamada -> {
            emTransacao.set(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            throw new org.springframework.web.client.ResourceAccessException("cadastro fora");
        });
        var entrada = new EstoqueMovimentoRequest(962L, depositoId, null, null, TipoMovimentoEstoque.ENTRADA, null,
                BigDecimal.TEN, BigDecimal.ONE, OrigemMovimentoEstoque.COMPRA, null, null, null);

        assertThatThrownBy(() -> movimentos.registrar(entrada, 1L))
                .isInstanceOf(org.springframework.web.client.ResourceAccessException.class);

        assertThat(emTransacao).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM estoque_movimento WHERE produto_id = 962", Integer.class)).isZero();
    }
}
