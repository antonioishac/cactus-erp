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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Massa de demonstração do PDV: puxa o cadastro do ERP (sincronizacao-service no ar), abre caixas, registra vendas pelos
 * serviços reais (a baixa de estoque local acontece no {@code finalizarVenda}), fecha os movimentos e envia tudo ao ERP.
 *
 * <p>Só roda no schema de teste {@code cactus_pdv_e2e} (nunca o real) e NÃO reverte: a ideia é deixar os dados para ver
 * nas telas. Fora do {@code mvn test} padrão: precisa de {@code DB_PASSWORD} e {@code MASSA_PDV=1}, e do ERP local de pé
 * com um servidor de token em {@code http://localhost:18082/token} (ver {@code tools/massa-demo}).
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "MASSA_PDV", matches = "1")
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
        "cactus.pdv.sync.dispositivo-id=PDV-DEMO-01",
        "cactus.pdv.sync.deposito-id=6",
        "cactus.pdv.sync.produto.subgrupo-padrao-id=1",
        "cactus.pdv.sync.produto.tipo-padrao-id=1",
        "cactus.pdv.sync.produto.grupo-tributario-padrao-id=1"})
class MassaDemoPdvIT {

    @Autowired SincronizacaoPullService pull;
    @Autowired SincronizacaoEnvioService envio;
    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository tipoPagamentoRepo;

    private final Random sorteio = new Random(2026_12_18);

    @Test
    void sincronizaVendeFechaEEnvia() {
        prepararPadroes();
        for (int i = 0; i < 3; i++) pull.executar(); // cadastro, operadores, formas de pagamento, saldos, configuração
        int produtos = contar("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP IS NOT NULL");
        System.out.println("MASSA produtos importados do ERP: " + produtos);
        assertThat(produtos).isGreaterThan(50);

        List<Produto> vendaveis = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().signum() > 0 && estoque(p).signum() > 0).toList();
        assertThat(vendaveis).as("produtos com saldo vindo do ERP").isNotEmpty();
        List<TipoPagamento> formas = tipoPagamentoRepo.findAll();
        PdvOperador gerente = operadorRepo.findByLogin("gerente.marcos").orElseThrow(() -> new IllegalStateException("gerente não importado"));

        String[][] turnos = {{"caixa.tatiane", "CAIXA 01"}, {"caixa.jonas", "CAIXA 02"}};
        int totalVendas = 0;
        for (String[] turno : turnos) {
            PdvOperador operador = operadorRepo.findByLogin(turno[0]).orElseThrow(() -> new IllegalStateException(turno[0] + " não importado"));
            PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().stream().filter(c -> c.getNome().equals(turno[1])).findFirst().orElseThrow();
            PdvMovimento mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("200.00"), "PDV-DEMO-01");
            sessao.iniciarSessao(mov);
            for (int v = 0; v < 45; v++) {
                if (vender(mov, vaendaveisAleatorios(vendaveis), formas)) totalVendas++;
            }
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial().add(totalDinheiro(mov)), gerente);
            sessao.encerrarSessao();
        }
        System.out.println("MASSA vendas finalizadas no PDV: " + totalVendas);
        assertThat(totalVendas).isGreaterThan(40);

        envio.executar();
        Map<String, Object> resumo = jdbc.queryForMap("SELECT SUM(STATUS='E') enviados, SUM(STATUS='P') pendentes, SUM(STATUS NOT IN ('E','P')) outros FROM SINCRONIZACAO_ENVIO");
        System.out.println("MASSA envio ao ERP: " + resumo);
    }

    /** Reenvia o que ficou rejeitado/pendente (depois de corrigir o cadastro no ERP): puxa de novo, zera as rejeições e envia em lotes. */
    @Test
    void reenviaPendentes() {
        pull.executar();
        jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET STATUS = 'P', TENTATIVAS = 0 WHERE STATUS = 'R'");
        for (int i = 0; i < 6; i++) envio.executar();
        System.out.println("MASSA reenvio: " + jdbc.queryForList("SELECT TIPO_REGISTRO t, STATUS s, COUNT(*) n FROM SINCRONIZACAO_ENVIO GROUP BY 1,2"));
    }

    private List<Produto> vaendaveisAleatorios(List<Produto> base) {
        int n = 1 + sorteio.nextInt(6);
        List<Produto> escolhidos = new ArrayList<>();
        for (int i = 0; i < n; i++) escolhidos.add(base.get(sorteio.nextInt(base.size())));
        return escolhidos;
    }

    private boolean vender(PdvMovimento mov, List<Produto> itens, List<TipoPagamento> formas) {
        try {
            PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
            sessao.setCupomAtivo(cupom);
            for (Produto p : itens) {
                BigDecimal qtd = "KG".equalsIgnoreCase(sigla(p))
                        ? new BigDecimal("0.350") : BigDecimal.valueOf(1 + sorteio.nextInt(8));
                vendaService.adicionarItem(cupom, p, qtd);
            }
            PdvVendaCabecalho atual = vendaService.buscarCupomAberto(mov).orElse(cupom);
            BigDecimal soma = jdbc.queryForObject("SELECT COALESCE(SUM(VALOR_TOTAL_ITEM),0) FROM PDV_VENDA_DETALHE WHERE ID_PDV_VENDA_CABECALHO = ? AND (CANCELADO IS NULL OR CANCELADO <> 'S')", BigDecimal.class, atual.getId());
            BigDecimal total = (atual.getValorFinal() != null ? atual.getValorFinal() : soma).setScale(2, RoundingMode.HALF_UP);
            TipoPagamento forma = formas.get(sorteio.nextInt(formas.size()));
            if (total.signum() <= 0) return false;
            vendaService.finalizarVenda(atual, List.of(new VendaService.PagamentoLancado(forma, total, String.valueOf(100000 + sorteio.nextInt(899999)), "Cielo", "C")));
            sessao.limparCupom();
            return true;
        } catch (RuntimeException e) {
            System.out.println("MASSA venda ignorada: " + e.getMessage());
            sessao.limparCupom();
            return false;
        }
    }

    private BigDecimal totalDinheiro(PdvMovimento mov) {
        BigDecimal soma = jdbc.queryForObject("SELECT COALESCE(SUM(t.VALOR),0) FROM PDV_TOTAL_TIPO_PAGAMENTO t JOIN PDV_VENDA_CABECALHO v ON v.ID = t.ID_PDV_VENDA_CABECALHO "
                + "JOIN PDV_TIPO_PAGAMENTO tp ON tp.ID = t.ID_PDV_TIPO_PAGAMENTO WHERE v.ID_PDV_MOVIMENTO = ? AND tp.CODIGO = '01'", BigDecimal.class, mov.getId());
        return soma == null ? BigDecimal.ZERO : soma;
    }

    private String sigla(Produto p) {
        List<String> r = jdbc.queryForList("SELECT SIGLA FROM PRODUTO_UNIDADE WHERE ID = ?", String.class, p.getProdutoUnidade());
        return r.isEmpty() ? "" : r.get(0);
    }

    private BigDecimal estoque(Produto p) {
        BigDecimal q = p.getQuantidadeEstoque();
        return q == null ? BigDecimal.ZERO : q;
    }

    private int contar(String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }

    /** Padrões que o importador usa quando o produto do ERP não traz classificação, e os caixas do PDV. */
    private void prepararPadroes() {
        jdbc.update("INSERT IGNORE INTO PRODUTO_TIPO (ID, CODIGO, DESCRICAO) VALUES (1, '00', 'Normal')");
        jdbc.update("INSERT IGNORE INTO TRIBUT_GRUPO_TRIBUTARIO (ID, DESCRICAO) VALUES (1, 'Padrão')");
        jdbc.update("INSERT IGNORE INTO PRODUTO_GRUPO (ID, NOME) VALUES (1, 'Geral')");
        jdbc.update("INSERT IGNORE INTO PRODUTO_SUBGRUPO (ID, ID_PRODUTO_GRUPO, NOME) VALUES (1, 1, 'Geral')");
        jdbc.update("INSERT IGNORE INTO PDV_CAIXA (ID, NOME, DATA_CADASTRO) VALUES (1, 'CAIXA 01', CURDATE()), (2, 'CAIXA 02', CURDATE())");
    }
}
