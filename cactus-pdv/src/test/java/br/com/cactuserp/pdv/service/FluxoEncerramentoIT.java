package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.*;
import br.com.cactuserp.pdv.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Encerramento com os recursos juntos (oferta, adicionais, couvert, taxa de serviço, desconto, vendedor por item,
 * orçamento), no schema {@code cactus_pdv_e2e}: confere os totais do cupom e o que é montado para o ERP.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class FluxoEncerramentoIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired ContaAbertaService contaService;
    @Autowired IntegracaoContaPdvService integracao;
    @Autowired VendaService vendaService;
    @Autowired DescontoAcrescimoService descontos;
    @Autowired OfertaPdvService ofertas;
    @Autowired OrcamentoErpService orcamentos;
    @Autowired MontadorPayloadErp montador;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;
    @org.springframework.test.context.bean.override.mockito.MockitoBean ErpSincronizacaoClient erp;

    PdvOperador operador;
    PdvOperador gerente;
    PdvMovimento mov;
    Produto refri;
    Produto lanche;
    Produto couvert;
    TipoPagamento dinheiro;

    @BeforeEach
    void preparar() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO () VALUES ()");
        }
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_COMANDAS='S', TAXA_SERVICO_PADRAO='S', TAXA_SERVICO_PERCENTUAL=10");
        operador = operador("caixa.tatiane", "O");
        gerente = operador("gerente.marcos", "G");
        if (caixaRepo.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME) VALUES ('CAIXA IT 1')");
        }
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-FLUXO");
        sessao.iniciarSessao(mov);
        refri = produto(9100001, "IT REFRI", "5.00");
        lanche = produto(9100002, "IT LANCHE", "17.90");
        couvert = produto(9100003, "IT COUVERT", "8.00");
        dinheiro = formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseGet(() -> {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, PERMITE_TROCO, CODIGO_PAGAMENTO_NFCE) "
                    + "VALUES ('01', 'DINHEIRO', 'S', '01')");
            return formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseThrow();
        });
        jdbc.update("REPLACE INTO OFERTA_CATALOGO (ID, DADOS) VALUES (9100, ?)",
                "{\"nome\":\"LEVE 3 PAGUE 2\",\"tipo\":\"LEVE_PAGUE\",\"pagueQuantidade\":2,"
                        + "\"itens\":[{\"produtoErpId\":9100001,\"quantidade\":3}]}");
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM OFERTA_CATALOGO WHERE ID = 9100");
        try {
            vendaService.buscarCupomAberto(mov).ifPresent(c -> {
                integracao.liberarSeImportada(c);
                vendaService.cancelarCupom(c);
            });
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        } catch (RuntimeException e) {
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
        } finally {
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    @Test
    void balcaoComOfertaAdicionaisDescontoEVendedorPorItem() {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItem(cupom, refri, new BigDecimal("3"));
        var comBacon = vendaService.adicionarItemComOpcoes(cupom, lanche, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(new BigDecimal("2.50"), "Bacon"));
        orcamentos.definirVendedorDoItem(cupom, comBacon.getDetalhe().getItem(), new OrcamentoErpService.Vendedor(77, "Ana"));
        // desconto na linha e depois mais um item com o MESMO objeto em mãos (como o caixa faz)
        PdvVendaDetalhe linha = vendaService.listarDetalhes(cupom).get(1);
        ofertas.aplicarAjusteNoItem(linha, TipoOperacaoDescontoAcrescimo.DESCONTO, new BigDecimal("1.40"),
                TipoEntradaValor.VALOR_RS, gerente);
        vendaService.adicionarItem(cupom, couvert, BigDecimal.ONE);
        assertThat(conferir(cupom.getId())).as("15-5 + 20,40-1,40 + 8").isEqualByComparingTo("37.00");

        descontos.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.DESCONTO, new BigDecimal("3.70"),
                TipoEntradaValor.VALOR_RS, gerente);
        assertThat(conferir(cupom.getId())).isEqualByComparingTo("33.30");

        Map<String, Object> p = finalizarEConferir(cupom.getId(), "33.30");
        assertThat(itens(p)).filteredOn(i -> "Bacon".equals(i.get("textoOpcoes")))
                .singleElement().satisfies(i -> assertThat(((Number) i.get("vendedorId")).longValue()).isEqualTo(77L));
    }

    @Test
    void itemLancadoDepoisDeDescontoECancelamentoNaoPerdeOAjuste() {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItem(cupom, lanche, BigDecimal.ONE);
        ofertas.aplicarAjusteNoItem(vendaService.listarDetalhes(cupom).get(0), TipoOperacaoDescontoAcrescimo.DESCONTO,
                new BigDecimal("0.90"), TipoEntradaValor.VALOR_RS, gerente);
        vendaService.adicionarItem(cupom, couvert, BigDecimal.ONE);
        assertThat(conferir(cupom.getId())).isEqualByComparingTo("25.00");
        vendaService.cancelarItem(vendaService.listarDetalhes(cupom).get(1));
        vendaService.adicionarItemComOpcoes(cupom, couvert, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(new BigDecimal("1.00"), "Extra"));
        assertThat(conferir(cupom.getId())).isEqualByComparingTo("26.00");
    }

    @Test
    void comandaComCouvertTaxaDeServicoEDesconto() {
        ContaAberta conta = contaService.abrirContaComanda("FLUXO-" + System.nanoTime() % 1_000_000, operador);
        contaService.lancarItem(recarregar(conta), refri, new BigDecimal("3"), null, null, operador);
        contaService.lancarItem(recarregar(conta), lanche, BigDecimal.ONE, null, null, operador,
                new OpcaoProdutoService.Selecao(new BigDecimal("2.50"), "Bacon"), false);
        contaService.lancarItem(recarregar(conta), couvert, new BigDecimal("2"), null, null, operador,
                OpcaoProdutoService.Selecao.NENHUMA, true);
        BigDecimal totalConta = recarregar(conta).getValorTotal();
        assertThat(totalConta).as("15 + 20,40 + 16 + 10% sem o couvert").isEqualByComparingTo("54.94");

        sessao.limparCupom();
        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());
        assertThat(conferir(cupom.getId())).isEqualByComparingTo(totalConta);
        descontos.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.DESCONTO, new BigDecimal("4.94"),
                TipoEntradaValor.VALOR_RS, gerente);
        assertThat(conferir(cupom.getId())).isEqualByComparingTo("50.00");
        finalizarEConferir(cupom.getId(), "50.00");
    }

    @Test
    void orcamentoComDescontoNoTotalEItemExtraComOferta() throws Exception {
        var resposta = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(Map.of(
                "id", 9, "vendedorId", 7, "vendedorNome", "Ana", "valorTotal", 17,
                "itens", List.of(Map.of("produtoId", 9100002, "quantidade", 2, "valorUnitario", 10, "valorDesconto", 3)))));
        org.mockito.Mockito.when(erp.post(org.mockito.ArgumentMatchers.contains("/reservar"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(resposta);
        PdvVendaCabecalho cupom = orcamentos.importar(
                new OrcamentoErpService.Orcamento(9, "", "Ana", 7L, null, null, new BigDecimal("17"), List.of()),
                vendaService.abrirCupomSeNaoExistir(mov));
        vendaService.adicionarItem(cupom, refri, new BigDecimal("3"));
        assertThat(conferir(cupom.getId())).isEqualByComparingTo("27.00");
        descontos.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.DESCONTO, new BigDecimal("2.70"),
                TipoEntradaValor.VALOR_RS, gerente);
        Map<String, Object> p = finalizarEConferir(cupom.getId(), "24.30");
        assertThat(((Number) p.get("vendedorId")).longValue()).isEqualTo(7L);
    }

    /** O cupom fecha consigo mesmo: itens = documento = produtos - desconto + acréscimo. */
    private BigDecimal conferir(Long id) {
        Map<String, Object> c = jdbc.queryForMap("SELECT * FROM PDV_VENDA_CABECALHO WHERE ID = ?", id);
        BigDecimal doc = (BigDecimal) c.get("VALOR_TOTAL_DOCUMENTO");
        assertThat(jdbc.queryForObject("SELECT SUM(VALOR_TOTAL) FROM PDV_VENDA_DETALHE WHERE ID_PDV_VENDA_CABECALHO = ? "
                + "AND CANCELADO = 'N'", BigDecimal.class, id)).as("soma dos itens").isEqualByComparingTo(doc);
        assertThat(((BigDecimal) c.get("VALOR_TOTAL_PRODUTOS")).subtract((BigDecimal) c.get("VALOR_DESCONTO"))
                .add((BigDecimal) c.get("VALOR_ACRESCIMO"))).as("produtos - desconto + acréscimo").isEqualByComparingTo(doc);
        return doc;
    }

    private Map<String, Object> finalizarEConferir(Long id, String total) {
        PdvVendaCabecalho cupom = vendaService.buscarCupomAberto(mov).orElseThrow();
        assertThat(cupom.getId()).isEqualTo(id);
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(cupom,
                List.of(new VendaService.PagamentoLancado(dinheiro, new BigDecimal("100"))));
        integracao.vincularAposFinalizar(fechada);
        Map<String, Object> p = montador.venda(id);
        assertThat(num(p.get("valorFinal"))).isEqualByComparingTo(total);
        assertThat(num(p.get("valorRecebido")).subtract(num(p.get("valorTroco")))).isEqualByComparingTo(total);
        assertThat(num(p.get("valorTotalProdutos")).subtract(num(p.get("valorDesconto"))).add(num(p.get("valorAcrescimo"))))
                .isEqualByComparingTo(total);
        assertThat(itens(p).stream().map(i -> num(i.get("valorTotal"))).reduce(BigDecimal.ZERO, BigDecimal::add))
                .as("itens enviados ao ERP").isEqualByComparingTo(total);
        for (Map<String, Object> i : itens(p)) {
            assertThat(num(i.get("valorUnitario")).multiply(num(i.get("quantidade")))
                    .subtract(num(i.get("valorDesconto"))).add(num(i.get("valorAcrescimo"))))
                    .isEqualByComparingTo(num(i.get("valorTotal")));
        }
        return p;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> itens(Map<String, Object> p) {
        return (List<Map<String, Object>>) p.get("itens");
    }

    private static BigDecimal num(Object o) {
        return new BigDecimal(o.toString());
    }

    private ContaAberta recarregar(ContaAberta c) {
        return contaService.buscarComItens(c.getId()).orElseThrow();
    }

    private PdvOperador operador(String login, String nivel) {
        return operadorRepo.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadorRepo.findByLogin(login).orElseThrow();
        });
    }

    private Produto produto(long idErp, String nome, String preco) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = ?", Integer.class, idErp) == 0) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) SELECT 'TIPO IT' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM PRODUTO_TIPO)");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) SELECT 'GRUPO IT' FROM DUAL "
                    + "WHERE NOT EXISTS (SELECT 1 FROM TRIBUT_GRUPO_TRIBUTARIO)");
            try {
                importador.importarProduto(new ObjectMapper().readTree("{\"id\": " + idErp + ", \"nome\": \"" + nome
                        + "\", \"descricaoPdv\": \"" + nome + "\", \"produtoUnidadeSigla\": \"UN\", \"valorVenda\": " + preco
                        + ", \"quantidadeEstoque\": 1000, \"situacao\": \"ATIVO\"}"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        return produtoRepo.findById(jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = ?", Long.class, idErp)).orElseThrow();
    }
}
