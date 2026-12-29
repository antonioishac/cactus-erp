package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.TipoEntradaValor;
import br.com.cactuserp.pdv.entity.TipoOperacaoDescontoAcrescimo;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Item com adicional: o preço da conta chega ao cupom e não agrupa com o item simples. */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class OpcaoContaPdvIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired ContaAbertaService contaService;
    @Autowired IntegracaoContaPdvService integracao;
    @Autowired VendaService vendaService;
    @Autowired DescontoAcrescimoService descontoAcrescimo;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;

    PdvOperador operador;
    PdvOperador gerente;
    PdvMovimento mov;
    Produto produto;

    @BeforeEach
    void abrir() {
        operador = semear("caixa.tatiane", "O");
        gerente = semear("gerente.marcos", "G");
        if (caixaRepo.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME, DATA_CADASTRO) VALUES ('CAIXA 01', CURDATE())");
        }
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-OPCOES");
        sessao.iniciarSessao(mov);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO () VALUES ()");
        }
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_COMANDAS='S'");
        produto = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().signum() > 0 && p.getValorVenda().compareTo(new BigDecimal("50")) < 0)
                .findFirst().orElseGet(this::semearProduto);
    }

    private PdvOperador semear(String login, String nivel) {
        return operadorRepo.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadorRepo.findByLogin(login).orElseThrow();
        });
    }

    private Produto semearProduto() {
        jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) VALUES ('TIPO IT')");
        jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('GRUPO IT')");
        try {
            importador.importarProduto(new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                    "{\"id\": 9000003, \"nome\": \"PRODUTO IT ESPERA\", \"descricaoPdv\": \"IT ESPERA\", "
                            + "\"produtoUnidadeSigla\": \"UN\", \"valorVenda\": 10.00, \"quantidadeEstoque\": 100, \"situacao\": \"ATIVO\"}"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        Long id = jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = 9000003", Long.class);
        return produtoRepo.findById(id).orElseThrow();
    }

    @AfterEach
    void fechar() {
        try {
            vendaService.buscarCupomAberto(mov).ifPresent(vendaService::cancelarCupom);
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        } catch (RuntimeException e) {
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
        } finally {
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    @Test
    void adicionalVaiAoCupomComOPrecoDaContaESemAgrupar() {
        ContaAberta conta = contaService.abrirContaComanda("IT-OPC-" + System.currentTimeMillis() % 100000, operador);
        lancar(conta, OpcaoProdutoService.Selecao.NENHUMA);
        lancar(conta, new OpcaoProdutoService.Selecao(new BigDecimal("3.50"), "Borda: Catupiry"));

        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);

        var itens = vendaService.listarDetalhes(cupom);
        BigDecimal base = produto.getValorVenda();
        org.assertj.core.api.Assertions.assertThat(itens).hasSize(3);
        org.assertj.core.api.Assertions.assertThat(itens).anySatisfy(i -> {
            org.assertj.core.api.Assertions.assertThat(i.getValorOpcoes()).isEqualByComparingTo("3.50");
            org.assertj.core.api.Assertions.assertThat(i.getValorUnitario()).isEqualByComparingTo(base.add(new BigDecimal("3.50")));
            org.assertj.core.api.Assertions.assertThat(i.getQuantidade()).isEqualByComparingTo("1");
        });
        org.assertj.core.api.Assertions.assertThat(itens).anySatisfy(i ->
                org.assertj.core.api.Assertions.assertThat(i.getQuantidade()).isEqualByComparingTo("2"));
        org.assertj.core.api.Assertions.assertThat(
                contaService.buscarComItens(conta.getId()).orElseThrow().getItens())
                .anySatisfy(i -> org.assertj.core.api.Assertions.assertThat(i.getObservacao()).isEqualTo("Borda: Catupiry"));
    }

    @Test
    void textoDasOpcoesEGravadoMesmoSemPrecoNaContaENaVendaDireta() {
        ContaAberta conta = contaService.abrirContaComanda("IT-TO-" + System.currentTimeMillis() % 100000, operador);
        lancar(conta, new OpcaoProdutoService.Selecao(BigDecimal.ZERO, "Ponto: Bem passado"));

        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());
        vendaService.adicionarItemComOpcoes(cupom, produto, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(BigDecimal.ZERO, "Ponto: Mal passado"));
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);

        assertThat(vendaService.listarDetalhes(cupom))
                .extracting(i -> i.comOpcoes("X"))
                .containsExactlyInAnyOrder("X (Ponto: Bem passado)", "X (Ponto: Mal passado)", "X");
    }

    @Test
    void biparDeNovoItemImportadoComTaxaNaoPerdeOAcrescimo() {
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET TAXA_SERVICO_PADRAO='S', TAXA_SERVICO_PERCENTUAL=10");
        ContaAberta conta = contaService.abrirContaComanda("IT-TX-" + System.currentTimeMillis() % 100000, operador);
        lancar(conta, OpcaoProdutoService.Selecao.NENHUMA);
        BigDecimal totalConta = contaService.buscarComItens(conta.getId()).orElseThrow().getValorTotal();

        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);

        BigDecimal esperado = totalConta.add(produto.getValorVenda());
        var itens = vendaService.listarDetalhes(cupom);
        assertThat(itens.stream().map(i -> i.getValorTotal()).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(esperado);
        assertThat(vendaService.buscarCupomAberto(mov).orElseThrow().getValorTotalDocumento())
                .isEqualByComparingTo(esperado);
    }

    @Test
    void couvertNaoPagaTaxaDeServicoNaContaNemNoCupom() {
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET TAXA_SERVICO_PADRAO='S', TAXA_SERVICO_PERCENTUAL=10");
        ContaAberta conta = contaService.abrirContaComanda("IT-CV-" + System.currentTimeMillis() % 100000, operador);
        // item comum em linha própria (tem adicional) para não se misturar ao couvert, que usa o mesmo produto
        lancar(conta, new OpcaoProdutoService.Selecao(new BigDecimal("3.50"), "Borda"));
        contaService.lancarItem(contaService.buscarComItens(conta.getId()).orElseThrow(), produto, new BigDecimal("2"),
                null, null, operador, OpcaoProdutoService.Selecao.NENHUMA, true);
        ContaAberta lida = contaService.buscarComItens(conta.getId()).orElseThrow();
        BigDecimal taxa = produto.getValorVenda().add(new BigDecimal("3.50")).multiply(new BigDecimal("0.10"));
        assertThat(lida.getValorTaxaServico()).isEqualByComparingTo(taxa);

        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());

        var itens = vendaService.listarDetalhes(cupom);
        assertThat(itens).anySatisfy(i -> {
            assertThat(i.getQuantidade()).isEqualByComparingTo("2");
            assertThat(i.getValorAcrescimo()).isEqualByComparingTo("0");
        });
        assertThat(vendaService.buscarCupomAberto(mov).orElseThrow().getValorTotalDocumento())
                .isEqualByComparingTo(lida.getValorTotal());
    }

    @Test
    void descontoEAcrescimoNaVendaTotalPreservamATaxaDeServico() {
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET TAXA_SERVICO_PADRAO='S', TAXA_SERVICO_PERCENTUAL=10");
        ContaAberta conta = contaService.abrirContaComanda("IT-DT-" + System.currentTimeMillis() % 100000, operador);
        lancar(conta, OpcaoProdutoService.Selecao.NENHUMA);
        BigDecimal totalConta = contaService.buscarComItens(conta.getId()).orElseThrow().getValorTotal();
        PdvVendaCabecalho cupom = integracao.importarParaCupom(conta.getId());

        descontoAcrescimo.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.DESCONTO,
                BigDecimal.ONE, TipoEntradaValor.VALOR_RS, gerente);
        assertThat(totalDoCupom()).isEqualByComparingTo(totalConta.subtract(BigDecimal.ONE));

        // reaplicar como acréscimo troca a operação do operador, sem somar nem apagar a taxa
        descontoAcrescimo.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.ACRESCIMO,
                new BigDecimal("2"), TipoEntradaValor.VALOR_RS, gerente);
        assertThat(totalDoCupom()).isEqualByComparingTo(totalConta.add(new BigDecimal("2")));
        descontoAcrescimo.aplicarEmVendaTotal(cupom, TipoOperacaoDescontoAcrescimo.ACRESCIMO,
                BigDecimal.ONE, TipoEntradaValor.VALOR_RS, gerente);
        assertThat(totalDoCupom()).isEqualByComparingTo(totalConta.add(BigDecimal.ONE));
    }

    @Test
    void levePagueERefeitoAIncluirECancelarItem() {
        jdbc.update("UPDATE PRODUTO SET ID_ERP = COALESCE(ID_ERP, 9000000 + ID) WHERE ID = ?", produto.getId());
        Long idErp = jdbc.queryForObject("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class, produto.getId());
        jdbc.update("REPLACE INTO OFERTA_CATALOGO (ID, DADOS) VALUES (900001, ?)", "{\"nome\":\"3x2\",\"tipo\":\"LEVE_PAGUE\","
                + "\"pagueQuantidade\":2,\"itens\":[{\"produtoErpId\":" + idErp + ",\"quantidade\":3}]}");
        try {
            PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
            vendaService.adicionarItem(cupom, produto, new BigDecimal("2"));
            vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
            BigDecimal preco = vendaService.listarDetalhes(cupom).get(0).getValorUnitario();

            assertThat(totalDoCupom()).isEqualByComparingTo(preco.multiply(new BigDecimal("2")));
            vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
            assertThat(totalDoCupom()).isEqualByComparingTo(preco.multiply(new BigDecimal("3")));

            vendaService.cancelarItem(vendaService.listarDetalhes(cupom).get(0));
            assertThat(totalDoCupom()).isEqualByComparingTo("0");
        } finally {
            jdbc.update("DELETE FROM OFERTA_CATALOGO WHERE ID = 900001");
        }
    }

    private BigDecimal totalDoCupom() {
        return vendaService.buscarCupomAberto(mov).orElseThrow().getValorTotalDocumento();
    }

    private void lancar(ContaAberta conta, OpcaoProdutoService.Selecao selecao) {
        contaService.lancarItem(contaService.buscarComItens(conta.getId()).orElseThrow(), produto, BigDecimal.ONE,
                null, null, operador, selecao, false);
    }
}
