package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.Cliente;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.ClienteRepository;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Valida a sincronização nos dois sentidos, com o ERP local no ar: (1) o cadastro que o PDV puxa do ERP (formas, operadores,
 * clientes, produtos, saldos, configuração da loja) e (2) tudo que o PDV registra e envia (abertura, venda por cada forma de
 * pagamento, cancelamento, devolução, sangria, suprimento, fiado, estoque, conferência), conferindo o status FINAL no ERP
 * (PROCESSADO/ERRO) pelo endpoint de retorno, não só o "enviado" do PDV.
 *
 * <p>Só no schema {@code cactus_pdv_e2e}. Precisa de {@code VALIDA_SYNC=1}, {@code DB_PASSWORD}, ERP + RabbitMQ no ar e o
 * servidor de token em {@code http://localhost:18082/token} (ver {@code tools/massa-demo}).
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "VALIDA_SYNC", matches = "1")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "cactus.pdv.sync.habilitado=true",
        "cactus.pdv.sync.erp-url=http://localhost:8087",
        "cactus.pdv.sync.token-url=http://localhost:18082/token",
        "cactus.pdv.sync.loja-id=1",
        "cactus.pdv.sync.client-id=demo",
        "cactus.pdv.sync.client-secret=demo",
        "cactus.pdv.sync.envio.a-partir-de=2026-01-01",
        "cactus.pdv.sync.dispositivo-id=PDV-VALIDA-01",
        "cactus.pdv.sync.deposito-id=6",
        "cactus.pdv.sync.produto.subgrupo-padrao-id=1",
        "cactus.pdv.sync.produto.tipo-padrao-id=1",
        "cactus.pdv.sync.produto.grupo-tributario-padrao-id=1"})
class ValidacaoSincronizacaoPdvIT {

    @Autowired SincronizacaoPullService pull;
    @Autowired SincronizacaoEnvioService envio;
    @Autowired br.com.cactuserp.pdv.config.log.IncidenteService incidentes;
    @Autowired IntervencaoService intervencoes;
    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired ConferenciaCaixaService conferenciaService;
    @Autowired OperacaoCaixaService operacaoCaixaService;
    @Autowired CancelamentoVendaService cancelamentoService;
    @Autowired DevolucaoService devolucaoService;
    @Autowired FiadoService fiadoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;
    @Autowired ClienteRepository clienteRepo;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cadastroDoErpChegaNoPdvEOQueOPdvRegistraChegaNoErp() throws Exception {
        // ---------------- ERP -> PDV
        for (int i = 0; i < 3; i++) pull.executar();
        Map<String, Integer> cadastro = new TreeMap<>();
        cadastro.put("formas de pagamento", contar("SELECT COUNT(*) FROM PDV_TIPO_PAGAMENTO WHERE ID_ERP IS NOT NULL"));
        cadastro.put("operadores", contar("SELECT COUNT(*) FROM PDV_OPERADOR WHERE ID_ERP IS NOT NULL"));
        cadastro.put("clientes", contar("SELECT COUNT(*) FROM CLIENTE WHERE ID_ERP IS NOT NULL"));
        cadastro.put("produtos", contar("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP IS NOT NULL"));
        cadastro.put("produtos com saldo", contar("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP IS NOT NULL AND QUANTIDADE_ESTOQUE > 0"));
        cadastro.put("configuração da loja", contar("SELECT COUNT(*) FROM LOJA_CONFIGURACAO"));
        System.out.println("SYNC-PULL " + cadastro);
        cadastro.forEach((nome, qtd) -> assertThat(qtd).as("importado do ERP: " + nome).isGreaterThan(0));
        assertThat(contar("SELECT COUNT(*) FROM LOJA_CONFIGURACAO WHERE CHAR_LENGTH(CNPJ) = 14 AND RAZAO_SOCIAL IS NOT NULL "
                + "AND CRT IS NOT NULL")).as("emitente fiscal (CNPJ/razão/CRT) veio do ERP").isEqualTo(1);
        assertThat(contar("SELECT COUNT(*) FROM SINCRONIZACAO_CURSOR WHERE ULTIMO_ERRO IS NOT NULL")).as("entidades do pull com erro").isZero();

        // ---------------- PDV -> ERP: operações de um turno completo
        PdvOperador operador = operadorRepo.findByLogin("caixa.tatiane").orElseThrow();
        PdvOperador gerente = operadorRepo.findByLogin("gerente.marcos").orElseThrow();
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(1);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        PdvMovimento mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("150.00"), "PDV-VALIDA-01");
        sessao.iniciarSessao(mov);

        List<Produto> produtos = produtoRepo.findAll().stream()
                .filter(p -> doErp("PRODUTO", p.getId()) && p.getValorVenda() != null && p.getValorVenda().signum() > 0
                        && p.getValorVenda().compareTo(new BigDecimal("60")) < 0 && estoque(p).compareTo(new BigDecimal("20")) > 0)
                .limit(8).toList();
        assertThat(produtos).as("produtos vindos do ERP com saldo").hasSizeGreaterThanOrEqualTo(2);

        List<TipoPagamento> formas = formaRepo.findAll().stream().filter(f -> doErp("PDV_TIPO_PAGAMENTO", f.getId())).toList();
        List<PdvVendaCabecalho> vendas = new ArrayList<>();
        int i = 0;
        for (TipoPagamento forma : formas) {
            PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
            sessao.setCupomAtivo(cupom);
            vendaService.adicionarItem(cupom, produtos.get(i % produtos.size()), new BigDecimal("2"));
            cupom = vendaService.buscarCupomAberto(mov).orElseThrow();
            BigDecimal total = cupom.getValorTotalDocumento();
            VendaService.PagamentoLancado lanc = "S".equals(forma.getTef())
                    ? new VendaService.PagamentoLancado(forma, total, "NSU9" + forma.getId(), "Cielo", "C")
                    : new VendaService.PagamentoLancado(forma, total);
            vendas.add(vendaService.finalizarVenda(cupom, List.of(lanc)));
            sessao.limparCupom();
            i++;
        }
        // venda com cliente identificado + pagamento misto + desconto
        Cliente cliente = clienteRepo.findAll().stream().filter(c -> doErp("CLIENTE", c.getId())).findFirst().orElseThrow();
        PdvVendaCabecalho comCliente = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(comCliente);
        vendaService.atualizarCliente(comCliente, cliente);
        vendaService.adicionarItem(comCliente, produtos.get(0), new BigDecimal("3"));
        vendaService.adicionarItem(comCliente, produtos.get(1), new BigDecimal("1"));
        comCliente = vendaService.buscarCupomAberto(mov).orElseThrow();
        BigDecimal t = comCliente.getValorTotalDocumento();
        TipoPagamento dinheiro = formas.stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseThrow();
        TipoPagamento pix = formas.stream().filter(f -> "17".equals(f.getCodigoPagamentoNfce())).findFirst().orElse(formas.get(1));
        PdvVendaCabecalho mista = vendaService.finalizarVenda(comCliente, List.of(
                new VendaService.PagamentoLancado(pix, new BigDecimal("1.00")),
                new VendaService.PagamentoLancado(dinheiro, t.add(new BigDecimal("20")))));
        sessao.limparCupom();
        vendas.add(mista);

        for (int r = 0; r < 3; r++) envio.executar(); // as vendas vão ao ERP antes do cancelamento: ele sobe como evento próprio
        // devolução parcial de um item + cancelamento de outra venda (recibo) + sangria + suprimento + fiado + conferência
        PdvVendaDetalhe item = vendaService.listarDetalhes(mista).get(0);
        devolucaoService.registrarDevolucao(item, BigDecimal.ONE, "Produto com defeito", operador, gerente);
        cancelamentoService.cancelar(vendas.get(0), "Cliente desistiu da compra, cancelamento autorizado", operador, gerente);
        operacaoCaixaService.registrarSuprimento(new BigDecimal("40.00"), "Reforço de troco", null);
        operacaoCaixaService.registrarSangria(new BigDecimal("60.00"), "Retirada para o cofre", null);
        fiadoService.registrarCompra(cliente, new BigDecimal("12.00"), null, operador);
        fiadoService.registrarPagamento(cliente, new BigDecimal("5.00"), operador, "Pagamento parcial na validação");
        incidentes.registrar("ValidacaoSync", "Incidente de teste senha=segredo123 cpf 123.456.789-09", new IllegalStateException("falha simulada"));
        intervencoes.registrar("Venda restrita: o atendente precisa conferir a idade.", java.time.LocalDateTime.now().minusSeconds(8), gerente.getLogin());
        movimentoRepoRefresh(mov);
        conferenciaService.salvar(movimentoRepoRefresh(mov), operador, gerente,
                Map.of(dinheiro, conferenciaService.calcularSaldoEsperadoDinheiro(movimentoRepoRefresh(mov))), "Conferência da validação");
        fechamentoService.fecharMovimento(movimentoRepoRefresh(mov), conferenciaService.calcularSaldoEsperadoDinheiro(movimentoRepoRefresh(mov)), gerente);
        sessao.encerrarSessao();

        // ---------------- envio + conferência do status FINAL no ERP
        for (int rodada = 0; rodada < 6; rodada++) { // o cancelamento só entra na fila depois que a venda foi enviada
            envio.executar();
        }
        Map<String, Map<String, Integer>> noErp = new TreeMap<>();
        long limite = System.currentTimeMillis() + 120_000;
        do {
            Thread.sleep(5000);
            noErp = statusNoErp();
        } while (System.currentTimeMillis() < limite && noErp.values().stream().anyMatch(m -> m.getOrDefault("RECEBIDO", 0) + m.getOrDefault("PUBLICADO", 0) > 0));
        envio.executar(); // confere o retorno: marca no PDV o que o ERP recusou
        System.out.println("SYNC-ENVIO no ERP por tipo/status: " + noErp);
        System.out.println("SYNC-ENVIO no PDV: " + jdbc.queryForList("SELECT TIPO_REGISTRO t, STATUS s, RESULTADO_ERP r, COUNT(*) n FROM SINCRONIZACAO_ENVIO GROUP BY 1,2,3"));
        System.out.println("SYNC-ERROS " + jdbc.queryForList("SELECT TIPO_REGISTRO, ID_ORIGEM, STATUS, COALESCE(MOTIVO_ERP, ULTIMO_ERRO) motivo FROM SINCRONIZACAO_ENVIO WHERE STATUS <> 'E' OR RESULTADO_ERP = 'X' LIMIT 40"));

        for (String tipo : List.of("ABERTURA_CAIXA", "VENDA_PDV", "CANCELAMENTO_VENDA_PDV", "DEVOLUCAO_PDV", "SANGRIA", "SUPRIMENTO",
                "FIADO_LANCAMENTO", "ESTOQUE_MOVIMENTO", "CONFERENCIA_CAIXA", "FECHAMENTO_CAIXA", "LOG_ERRO_PDV", "INTERVENCAO_PDV")) {
            assertThat(noErp.getOrDefault(tipo, Map.of()).values().stream().mapToInt(Integer::intValue).sum())
                    .as("registros do tipo " + tipo + " que chegaram ao ERP").isGreaterThan(0);
        }
        assertThat(noErp.values().stream().mapToInt(m -> m.getOrDefault("ERRO", 0)).sum()).as("registros recusados pelo ERP").isZero();
        assertThat(contar("SELECT COUNT(*) FROM SINCRONIZACAO_ENVIO WHERE STATUS IN ('P','B','R') OR RESULTADO_ERP = 'X'")).as("pendentes/recusados no PDV").isZero();
    }

    private PdvMovimento movimentoRepoRefresh(PdvMovimento mov) {
        return jdbc.queryForObject("SELECT ID FROM PDV_MOVIMENTO WHERE ID = ?", Long.class, mov.getId()) == null ? mov
                : movimentoRepo.findById(mov.getId()).orElseThrow();
    }

    @Autowired br.com.cactuserp.pdv.repository.PdvMovimentoRepository movimentoRepo;

    /** Lê do ERP (endpoint de retorno) quantos registros desta loja/dispositivo estão em cada status, por tipo. */
    private Map<String, Map<String, Integer>> statusNoErp() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String token = json.readTree(http.send(HttpRequest.newBuilder(URI.create("http://localhost:18082/token"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).body()).path("access_token").asText();
        Map<String, Map<String, Integer>> r = new TreeMap<>();
        for (int pagina = 0; pagina < 20; pagina++) {
            HttpResponse<String> resp = http.send(HttpRequest.newBuilder(URI.create("http://localhost:8087/api/v1/sync/retorno?lojaId=1&dispositivoId=PDV-VALIDA-01"
                    + "&status=RECEBIDO&status=PUBLICADO&status=PROCESSADO&status=ERRO&size=200&page=" + pagina))
                    .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) throw new IllegalStateException("retorno do ERP: HTTP " + resp.statusCode() + " " + resp.body());
            JsonNode conteudo = json.readTree(resp.body()).path("conteudo");
            if (!conteudo.isArray() || conteudo.isEmpty()) break;
            for (JsonNode n : conteudo) {
                r.computeIfAbsent(n.path("tipoRegistro").asText(), k -> new TreeMap<>()).merge(n.path("status").asText(), 1, Integer::sum);
            }
        }
        return r;
    }

    private boolean doErp(String tabela, Long id) {
        return contar("SELECT COUNT(*) FROM " + tabela + " WHERE ID = " + id + " AND ID_ERP IS NOT NULL") > 0;
    }

    private BigDecimal estoque(Produto p) {
        BigDecimal q = p.getQuantidadeEstoque();
        return q == null ? BigDecimal.ZERO : q;
    }

    private int contar(String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }
}
