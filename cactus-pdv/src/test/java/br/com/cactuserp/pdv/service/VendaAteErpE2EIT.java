package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Venda direta, com adicionais e importada de orçamento, todas com vendedor, do PDV até o {@code vendas-service} pelo
 * RabbitMQ. Precisa de {@code VALIDA_SYNC=1}, {@code DB_PASSWORD}, ERP no ar e, em {@code localhost:18082}, um emissor de
 * token {@code /admin} de usuário do ERP (cria o orçamento). O caixa usa o client da filial 1: {@code CACTUS_SYNC_CLIENT_ID}, {@code _SECRET}
 * e {@code _TOKEN_URL} (os mesmos do {@code sync.env}).
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "VALIDA_SYNC", matches = "1")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "cactus.pdv.sync.habilitado=true",
        "cactus.pdv.sync.erp-url=http://localhost:8087",
        "cactus.pdv.sync.token-url=${CACTUS_SYNC_TOKEN_URL:http://localhost:18082/token}",
        "cactus.pdv.sync.loja-id=1",
        "cactus.pdv.sync.client-id=${CACTUS_SYNC_CLIENT_ID:demo}",
        "cactus.pdv.sync.client-secret=${CACTUS_SYNC_CLIENT_SECRET:demo}",
        "cactus.pdv.sync.envio.a-partir-de=2026-01-01",
        "cactus.pdv.sync.dispositivo-id=${PROVA_DISPOSITIVO:PDV-E2E-VENDA}",
        "cactus.pdv.sync.deposito-id=6",
        "cactus.pdv.sync.produto.subgrupo-padrao-id=1",
        "cactus.pdv.sync.produto.tipo-padrao-id=1",
        "cactus.pdv.sync.produto.grupo-tributario-padrao-id=1"})
class VendaAteErpE2EIT {

    @Autowired SincronizacaoPullService pull;
    @Autowired SincronizacaoEnvioService envio;
    @Autowired FaixaPrecoService faixaPrecoService;
    @Autowired VendaService vendaService;
    @Autowired OrcamentoErpService orcamentos;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;

    /** Dispositivo novo a cada prova em schema recriado: o ERP deduplica por dispositivo + id local, que recomeça. */
    private final String dispositivo = System.getenv().getOrDefault("PROVA_DISPOSITIVO", "PDV-E2E-VENDA");

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void vendaDiretaComAdicionaisEDeOrcamentoChegaAoVendas() throws Exception {
        // padrões de produto novo apontados acima; o saldo volta do zero para o schema recém-recriado receber o cadastro
        jdbc.update("INSERT IGNORE INTO TRIBUT_GRUPO_TRIBUTARIO (ID, DESCRICAO) VALUES (1, 'GRUPO E2E')");
        jdbc.update("INSERT IGNORE INTO PRODUTO_TIPO (ID, DESCRICAO) VALUES (1, 'TIPO E2E')");
        jdbc.update("INSERT IGNORE INTO PRODUTO_GRUPO (ID, NOME) VALUES (1, 'GRUPO E2E')");
        jdbc.update("INSERT IGNORE INTO PRODUTO_SUBGRUPO (ID, ID_PRODUTO_GRUPO, NOME) VALUES (1, 1, 'SUBGRUPO E2E')");
        jdbc.update("DELETE FROM SINCRONIZACAO_CURSOR WHERE ENTIDADE IN ('PRODUTO', 'SALDO')");
        pull.executar();
        PdvOperador operador = operador("caixa.tatiane");
        PdvOperador gerente = operador("gerente.marcos");
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(1);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        PdvMovimento mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("100.00"), dispositivo);
        sessao.iniciarSessao(mov);
        // PROVA_GTIN: vende um produto recém-criado no ERP (cadastro -> caixa -> baixa)
        String gtin = System.getenv("PROVA_GTIN");
        Long idProduto = gtin != null ? jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE GTIN = ?", Long.class, gtin)
                : jdbc.queryForObject("SELECT MIN(ID) FROM PRODUTO WHERE ID_ERP < 9000000 AND VALOR_VENDA BETWEEN 1 AND 60 "
                        + "AND QUANTIDADE_ESTOQUE > 20", Long.class);
        Produto produto = produtoRepo.findById(idProduto).orElseThrow();
        long produtoErp = jdbc.queryForObject("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class, idProduto);
        TipoPagamento dinheiro = formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseThrow();
        var vendedor = orcamentos.vendedores().get(0);

        // direta
        PdvVendaCabecalho direta = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItem(direta, produto, new BigDecimal("2"));
        orcamentos.definirVendedor(direta, vendedor);
        direta = finalizar(mov, dinheiro);

        // com adicionais
        PdvVendaCabecalho adicionais = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItemComOpcoes(adicionais, produto, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(new BigDecimal("2.50"), "Bacon"));
        orcamentos.definirVendedor(adicionais, vendedor);
        adicionais = finalizar(mov, dinheiro);

        // de orçamento aprovado no ERP (2 x 10,00 com 10% de desconto)
        Long cliente = jdbc.queryForObject("SELECT MIN(ID_ERP) FROM CLIENTE WHERE ID_ERP IS NOT NULL", Long.class);
        long orcamentoId = erp("/api/v1/orcamentos",
                Map.of("condicoesPagamentoId", 1, "vendedorId", vendedor.id(), "clienteId", cliente));
        erp("/api/v1/orcamentos/" + orcamentoId + "/itens",
                Map.of("produtoId", produtoErp, "quantidade", 2, "valorUnitario", 10, "taxaDesconto", 10));
        erp("/api/v1/orcamentos/" + orcamentoId + "/enviar", null);
        erp("/api/v1/orcamentos/" + orcamentoId + "/aprovar", null);
        var aprovado = orcamentos.aprovados().stream().filter(o -> o.id() == orcamentoId).findFirst().orElseThrow();
        orcamentos.importar(aprovado, vendaService.abrirCupomSeNaoExistir(mov));
        PdvVendaCabecalho orcada = finalizar(mov, dinheiro);

        fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        sessao.encerrarSessao();

        List<Long> ids = List.of(direta.getId(), adicionais.getId(), orcada.getId());
        for (int i = 0; i < 4; i++) {
            envio.executar();
        }
        List<Map<String, Object>> noErp = List.of();
        for (int i = 0; i < 40 && noErp.size() < 3; i++) {
            Thread.sleep(3000);
            noErp = jdbc.queryForList("SELECT s.ID_LOCAL, v.vendedor_id, v.valor_final, v.situacao, i.valor_unitario, i.quantidade "
                    + "FROM SINCRONIZACAO_ENVIO s JOIN cactus_vendas.venda_pdv v ON v.id_origem = CONVERT(s.ID_ORIGEM USING utf8mb4) COLLATE utf8mb4_0900_ai_ci "
                    + "AND v.pdv_dispositivo_id = ? JOIN cactus_vendas.venda_pdv_item i ON i.venda_pdv_id = v.id "
                    + "WHERE s.TIPO_REGISTRO = 'VENDA_PDV' AND s.ID_LOCAL IN (?, ?, ?) ORDER BY s.ID_LOCAL", dispositivo, ids.get(0), ids.get(1), ids.get(2));
        }
        // a baixa de estoque vai por outra fila (estoque.movimento.q): uma por item vendido
        String baixas = "SELECT COUNT(*) FROM cactus_sincronizacao.registro_sincronizacao WHERE tipo_registro = 'ESTOQUE_MOVIMENTO' "
                + "AND dispositivo_id = ? AND status = 'PROCESSADO' AND JSON_EXTRACT(payload, '$.produtoId') = ? "
                + "AND data_criacao >= NOW() - INTERVAL 10 MINUTE";
        for (int i = 0; i < 40 && jdbc.queryForObject(baixas, Integer.class, dispositivo, produtoErp) < 3; i++) {
            Thread.sleep(3000);
        }
        assertThat(jdbc.queryForObject(baixas, Integer.class, dispositivo, produtoErp)).as("baixas aplicadas no ERP")
                .isGreaterThanOrEqualTo(3);
        System.out.println("E2E-VENDA " + noErp);
        System.out.println("E2E-ORCAMENTO " + jdbc.queryForList("SELECT * FROM cactus_vendas.venda_orcamento WHERE id = ?", orcamentoId));
        assertThat(noErp).hasSize(3).allSatisfy(v -> {
            assertThat(((Number) v.get("vendedor_id")).longValue()).isEqualTo(vendedor.id());
            assertThat(v.get("situacao")).isEqualTo("FECHADA");
        });
        assertThat((BigDecimal) noErp.get(1).get("valor_unitario")).as("preço com adicional")
                // o adicional soma sobre o preço da faixa vigente, quando o produto tem uma
                .isEqualByComparingTo(faixaPrecoService.calcular(produto, BigDecimal.ONE).getPrecoUnitario().add(new BigDecimal("2.50")));
        assertThat((BigDecimal) noErp.get(2).get("valor_final")).as("preço combinado no orçamento").isEqualByComparingTo("18");
    }

    /** O schema de teste acumula operadores de outras provas: fica o vinculado ao ERP. */
    private PdvOperador operador(String login) {
        Long id = jdbc.queryForObject("SELECT ID FROM PDV_OPERADOR WHERE LOGIN = ? ORDER BY ID_ERP IS NULL, ID LIMIT 1", Long.class, login);
        return operadorRepo.findById(id).orElseThrow();
    }

    private PdvVendaCabecalho finalizar(PdvMovimento mov, TipoPagamento dinheiro) {
        PdvVendaCabecalho cupom = vendaService.buscarCupomAberto(mov).orElseThrow();
        return vendaService.finalizarVenda(cupom,
                List.of(new VendaService.PagamentoLancado(dinheiro, cupom.getValorTotalDocumento())));
    }

    private long erp(String caminho, Object corpo) throws Exception {
        String token = json.readTree(http.send(HttpRequest.newBuilder(URI.create("http://localhost:18082/admin"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).body())
                .path("access_token").asText();
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:8088" + caminho))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo == null ? "" : json.writeValueAsString(corpo))).build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) {
            throw new IllegalStateException(caminho + " HTTP " + r.statusCode() + " " + r.body());
        }
        return json.readTree(r.body()).path("id").asLong();
    }
}
