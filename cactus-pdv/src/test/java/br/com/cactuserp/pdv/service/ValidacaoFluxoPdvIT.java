package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.TipoEntradaValor;
import br.com.cactuserp.pdv.entity.TipoOperacaoDescontoAcrescimo;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.ClienteRepository;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import br.com.cactuserp.pdv.service.dto.RelatorioZ;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Validação do fluxo de venda e de TODAS as formas de pagamento do PDV, ponta a ponta nos serviços reais, no schema
 * de teste {@code cactus_pdv_e2e} (nunca o real). Cada teste abre o próprio movimento e confere o que ficou no banco:
 * cabeçalho, pagamentos, baixa de estoque, troco, conferência de caixa e Relatório Z.
 *
 * <p>Precisa de {@code DB_PASSWORD}; os cadastros que faltarem são criados pelo próprio teste.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "VALIDA_PDV", matches = "1")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}"})
class ValidacaoFluxoPdvIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired ConferenciaCaixaService conferenciaService;
    @Autowired DescontoAcrescimoService descontoService;
    @Autowired OperacaoCaixaService operacaoCaixaService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;
    @Autowired ClienteRepository clienteRepo;
    @Autowired br.com.cactuserp.pdv.repository.PdvMovimentoRepository movimentoRepo;

    PdvOperador operador;
    PdvOperador gerente;
    PdvMovimento mov;
    Produto produto;

    @BeforeEach
    void abrirMovimento() {
        semearCadastros();
        operador = operadorRepo.findByLogin("caixa.tatiane").orElseThrow();
        gerente = operadorRepo.findByLogin("gerente.marcos").orElseThrow();
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        // um movimento aberto de rodada anterior bloquearia a abertura: fecha antes (schema de teste)
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("100.00"), "PDV-VALIDA");
        sessao.iniciarSessao(mov);
        produto = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().signum() > 0 && p.getValorVenda().compareTo(new BigDecimal("50")) < 0)
                .findFirst().orElseThrow();
    }

    @AfterEach
    void fechar() {
        try {
            vendaService.buscarCupomAberto(mov).ifPresent(vendaService::cancelarCupom);
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        } catch (RuntimeException ignorado) {
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
        } finally {
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    // ------------------------------------------------------------------ venda básica

    @Test
    void vendaEmDinheiroComTrocoBaixaEstoqueEGravaTudo() {
        BigDecimal antes = estoque(produto);
        PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("2"));
        BigDecimal total = total(cupom);
        assertThat(total).isEqualByComparingTo(produto.getValorVenda().multiply(new BigDecimal("2")));

        TipoPagamento dinheiro = forma("01");
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(cupom, List.of(new VendaService.PagamentoLancado(dinheiro, total.add(new BigDecimal("20")))));

        assertThat(fechada.getStatusVenda().name()).isEqualTo("F");
        assertThat(fechada.getValorTroco()).isEqualByComparingTo("20");
        assertThat(fechada.getHashRegistro()).as("hash do cabeçalho").isNotBlank();
        assertThat(pagamentos(fechada)).hasSize(1);
        assertThat(estoque(produto)).as("saldo local baixou 2").isEqualByComparingTo(antes.subtract(new BigDecimal("2")));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ESTOQUE_MOVIMENTO m JOIN PDV_VENDA_DETALHE d ON d.ID = m.ID_PDV_VENDA_DETALHE WHERE d.ID_PDV_VENDA_CABECALHO = ? AND m.TIPO_MOVIMENTO = 'S'", Integer.class, fechada.getId()))
                .as("movimento de saída do livro-razão").isEqualTo(1);
    }

    @Test
    void pagamentoMenorQueOTotalERejeitadoEOCupomContinuaAberto() {
        PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("1"));
        BigDecimal pouco = total(cupom).subtract(new BigDecimal("0.01"));
        assertThatThrownBy(() -> vendaService.finalizarVenda(cupom, List.of(new VendaService.PagamentoLancado(forma("01"), pouco))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("menor");
        assertThat(vendaService.buscarCupomAberto(mov)).isPresent();
        assertThat(pagamentos(cupom)).isEmpty();
    }

    @Test
    void excedenteEmFormaSemTrocoERejeitadoMasEmDinheiroPassa() {
        PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("1"));
        BigDecimal total = total(cupom);
        assertThatThrownBy(() -> vendaService.finalizarVenda(cupom,
                List.of(new VendaService.PagamentoLancado(forma("17"), total.add(new BigDecimal("5"))))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("não permite troco");
        assertThat(pagamentos(cupom)).as("nada gravado na falha").isEmpty();

        // PIX parcial + dinheiro a mais: o troco sai do dinheiro
        PdvVendaCabecalho ok = vendaService.finalizarVenda(cupom, List.of(
                new VendaService.PagamentoLancado(forma("17"), new BigDecimal("0.50")),
                new VendaService.PagamentoLancado(forma("01"), total)));
        assertThat(ok.getValorTroco()).isEqualByComparingTo("0.50");
    }

    // ------------------------------------------------------------------ cada forma de pagamento

    @Test
    void todasAsFormasDePagamentoCadastradasFechamUmaVenda() {
        List<TipoPagamento> formas = formaRepo.findAll().stream().filter(f -> !f.ehFiado()).toList();
        assertThat(formas).as("formas vindas do ERP").hasSizeGreaterThanOrEqualTo(4);
        for (TipoPagamento forma : formas) {
            PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("1"));
            BigDecimal total = total(cupom);
            VendaService.PagamentoLancado lanc = "S".equals(forma.getTef())
                    ? new VendaService.PagamentoLancado(forma, total, "NSU" + forma.getId(), "Cielo", "C").comParcelas("S".equals(forma.getGeraParcelas()) ? 3 : 1)
                    : new VendaService.PagamentoLancado(forma, total);
            PdvVendaCabecalho fechada = vendaService.finalizarVenda(cupom, List.of(lanc));
            sessao.limparCupom();

            assertThat(fechada.getStatusVenda().name()).as("forma " + forma.getDescricao()).isEqualTo("F");
            var pg = pagamentos(fechada);
            assertThat(pg).as("pagamentos da forma " + forma.getDescricao()).hasSize(1);
            assertThat(pg.get(0).get("ID_PDV_TIPO_PAGAMENTO")).isEqualTo(forma.getId());
            assertThat((BigDecimal) pg.get(0).get("VALOR")).isEqualByComparingTo(total);
            assertThat(pg.get(0).get("HASH_REGISTRO")).as("hash do pagamento").isNotNull();
            if ("S".equals(forma.getGeraParcelas()) && "S".equals(forma.getTef())) {
                assertThat(((Number) pg.get(0).get("PARCELAS")).intValue()).isEqualTo(3);
            }
            assertThat(forma.getCodigoPagamentoNfce()).as("tPag da NFC-e de " + forma.getDescricao()).isNotBlank();
        }
    }

    @Test
    void pagamentoMistoSomaECadaFormaFicaRegistrada() {
        PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("4"));
        BigDecimal total = total(cupom);
        BigDecimal metade = total.divide(new BigDecimal("2"), 2, java.math.RoundingMode.DOWN);
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(cupom, List.of(
                new VendaService.PagamentoLancado(forma("17"), metade),
                new VendaService.PagamentoLancado(forma("01"), total.subtract(metade))));
        assertThat(pagamentos(fechada)).hasSize(2);
        assertThat(fechada.getValorRecebido()).isEqualByComparingTo(total);
        assertThat(fechada.getValorTroco()).isEqualByComparingTo("0");
    }

    @Test
    void fiadoExigeClienteLimiteELancaNoLivroDoCliente() {
        jdbc.update("INSERT IGNORE INTO PDV_TIPO_PAGAMENTO (ID, CODIGO, DESCRICAO, TEF, IMPRIME_VINCULADO, PERMITE_TROCO, TEF_TIPO_GP, GERA_PARCELAS, CODIGO_PAGAMENTO_NFCE) "
                + "VALUES (990, '010', 'FIADO', 'N', 'N', 'N', 'N', 'N', '05')");
        TipoPagamento fiado = formaRepo.findById(990L).orElseThrow();
        assertThat(fiado.ehFiado()).isTrue();

        PdvVendaCabecalho semCliente = cupomComItem(produto, new BigDecimal("1"));
        assertThatThrownBy(() -> vendaService.finalizarVenda(semCliente, List.of(new VendaService.PagamentoLancado(fiado, total(semCliente)))))
                .hasMessageContaining("cliente");

        var cliente = clienteRepo.findAll().stream().findFirst().orElseThrow();
        jdbc.update("UPDATE CLIENTE SET FIADO_VALOR_TETO = 1000 WHERE ID = ?", cliente.getId());
        vendaService.atualizarCliente(semCliente, cliente);
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(semCliente, List.of(new VendaService.PagamentoLancado(fiado, total(semCliente))));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CLIENTE_FIADO_LANCAMENTO WHERE ID_PDV_VENDA_CABECALHO = ? AND TIPO_LANCAMENTO = 'C'", Integer.class, fechada.getId()))
                .isEqualTo(1);
    }

    // ------------------------------------------------------------------ itens

    @Test
    void cancelarItemEDescontoAlteramOTotalEOEstoqueSoBaixaOQueFicou() {
        Produto outro = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().signum() > 0 && !p.getId().equals(produto.getId())).findFirst().orElseThrow();
        BigDecimal estoqueOutro = estoque(outro);
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
        PdvVendaDetalhe item2 = vendaService.adicionarItem(cupom, outro, BigDecimal.ONE).getDetalhe();
        vendaService.cancelarItem(item2);

        PdvVendaDetalhe primeiro = vendaService.listarDetalhes(cupom).stream().filter(d -> d.getProduto().getId().equals(produto.getId())).findFirst().orElseThrow();
        descontoService.aplicarEmItem(primeiro, TipoOperacaoDescontoAcrescimo.DESCONTO, new BigDecimal("1.00"), TipoEntradaValor.VALOR_RS, gerente);

        PdvVendaCabecalho atual = vendaService.buscarCupomAberto(mov).orElseThrow();
        BigDecimal esperado = produto.getValorVenda().subtract(BigDecimal.ONE);
        assertThat(total(atual)).as("total = item1 - R$ 1,00 de desconto; item 2 cancelado").isEqualByComparingTo(esperado);

        vendaService.finalizarVenda(atual, List.of(new VendaService.PagamentoLancado(forma("01"), esperado)));
        assertThat(estoque(outro)).as("item cancelado não baixa estoque").isEqualByComparingTo(estoqueOutro);
    }

    @Test
    void cancelarCupomEmAbertoNaoBaixaEstoqueNemGeraPagamento() {
        BigDecimal antes = estoque(produto);
        PdvVendaCabecalho cupom = cupomComItem(produto, new BigDecimal("3"));
        PdvVendaCabecalho cancelado = vendaService.cancelarCupom(cupom);
        assertThat(cancelado.getStatusVenda().name()).isEqualTo("C");
        assertThat(estoque(produto)).isEqualByComparingTo(antes);
        assertThat(pagamentos(cancelado)).isEmpty();
    }

    // ------------------------------------------------------------------ caixa

    @Test
    void conferenciaERelatorioZBatemComODinheiroDaGaveta() {
        // venda 1: dinheiro com troco; venda 2: PIX exato (não entra na gaveta)
        PdvVendaCabecalho v1 = cupomComItem(produto, new BigDecimal("2"));
        BigDecimal t1 = total(v1);
        vendaService.finalizarVenda(v1, List.of(new VendaService.PagamentoLancado(forma("01"), t1.add(new BigDecimal("10")))));
        sessao.limparCupom();
        PdvVendaCabecalho v2 = cupomComItem(produto, new BigDecimal("1"));
        vendaService.finalizarVenda(v2, List.of(new VendaService.PagamentoLancado(forma("17"), total(v2))));
        sessao.limparCupom();

        operacaoCaixaService.registrarSuprimento(new BigDecimal("50.00"), "Reforço de troco", null);
        operacaoCaixaService.registrarSangria(new BigDecimal("30.00"), "Retirada para banco", null);

        mov = movimentoRepo.findById(mov.getId()).orElseThrow();
        // gaveta = fundo 100 + dinheiro recebido (t1+10) - troco 10 + suprimento 50 - sangria 30
        BigDecimal gaveta = new BigDecimal("100").add(t1).add(new BigDecimal("50")).subtract(new BigDecimal("30"));
        assertThat(conferenciaService.calcularSaldoEsperadoDinheiro(mov)).as("saldo esperado em dinheiro (forma de código 01 do ERP)").isEqualByComparingTo(gaveta);

        RelatorioZ z = fechamentoService.consolidarRelatorioZ(mov);
        assertThat(z.saldoEsperadoEmCaixa()).isEqualByComparingTo(gaveta);
        assertThat(z.vendasEmDinheiro()).as("vendas em dinheiro do Z").isEqualByComparingTo(t1.add(new BigDecimal("10")));
        assertThat(z.vendasPorForma()).as("Relatório Z lista as vendas por forma").isNotEmpty();
        assertThat(z.totalSuprimento()).isEqualByComparingTo("50");
        assertThat(z.totalSangria()).isEqualByComparingTo("30");

        PdvMovimento fechado = fechamentoService.fecharMovimento(mov, gaveta, gerente);
        assertThat(fechado.getStatusMovimento().name()).isEqualTo("F");
    }

    @Test
    void naoFechaCaixaComCupomEmAbertoNemSangriaSemObservacao() {
        cupomComItem(produto, BigDecimal.ONE);
        assertThat(fechamentoService.temCupomAberto(mov)).isTrue();
        assertThatThrownBy(() -> fechamentoService.fecharMovimento(mov, BigDecimal.ZERO, gerente)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> operacaoCaixaService.registrarSangria(new BigDecimal("10"), "", null)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> operacaoCaixaService.registrarSangria(new BigDecimal("500"), "Acima do limite", null))
                .hasMessageContaining("autorização");
    }

    // ------------------------------------------------------------------ apoio

    /** Cria o que faltar (operadores, caixa, formas, produtos, cliente): não depende do que outras rodadas deixaram. */
    private void semearCadastros() {
        semearOperador("caixa.tatiane", "O");
        semearOperador("gerente.marcos", "G");
        if (caixaRepo.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME) VALUES ('CAIXA IT 1')");
        }
        semearForma("01", "DINHEIRO", "N", "S", "N", "01");
        semearForma("17", "PIX", "N", "N", "N", "17");
        semearForma("03", "CREDITO", "S", "N", "S", "03");
        semearForma("04", "DEBITO", "S", "N", "N", "04");
        if (clienteRepo.count() == 0) {
            jdbc.update("INSERT INTO CLIENTE (NOME) VALUES ('CLIENTE IT')");
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE VALOR_VENDA > 0 AND VALOR_VENDA < 50", Integer.class) < 2) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) VALUES ('TIPO IT')");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('GRUPO IT')");
            for (long id : new long[]{9000021, 9000022}) {
                try {
                    importador.importarProduto(new com.fasterxml.jackson.databind.ObjectMapper().readTree("{\"id\": " + id
                            + ", \"nome\": \"PRODUTO IT " + id + "\", \"produtoUnidadeSigla\": \"UN\", \"valorVenda\": 10.00, "
                            + "\"quantidadeEstoque\": 100, \"situacao\": \"ATIVO\"}"));
                } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private void semearOperador(String login, String nivel) {
        if (operadorRepo.findByLogin(login).isEmpty()) {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
        }
    }

    private void semearForma(String codigo, String descricao, String tef, String troco, String parcelas, String tPag) {
        if (formaRepo.findAll().stream().noneMatch(f -> codigo.equals(f.getCodigo()))) {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, TEF, PERMITE_TROCO, GERA_PARCELAS, CODIGO_PAGAMENTO_NFCE) "
                    + "VALUES (?, ?, ?, ?, ?, ?)", codigo, descricao, tef, troco, parcelas, tPag);
        }
    }

    private PdvVendaCabecalho cupomComItem(Produto p, BigDecimal qtd) {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, p, qtd);
        return vendaService.buscarCupomAberto(mov).orElseThrow();
    }

    private BigDecimal total(PdvVendaCabecalho cupom) {
        return jdbc.queryForObject("SELECT COALESCE(VALOR_TOTAL_DOCUMENTO,0) FROM PDV_VENDA_CABECALHO WHERE ID = ?", BigDecimal.class, cupom.getId());
    }

    private List<java.util.Map<String, Object>> pagamentos(PdvVendaCabecalho cupom) {
        return jdbc.queryForList("SELECT * FROM PDV_TOTAL_TIPO_PAGAMENTO WHERE ID_PDV_VENDA_CABECALHO = ?", cupom.getId());
    }

    private TipoPagamento forma(String codigo) {
        return formaRepo.findAll().stream().filter(f -> codigo.equals(f.getCodigo())).findFirst().orElseThrow();
    }

    private BigDecimal estoque(Produto p) {
        return jdbc.queryForObject("SELECT COALESCE(QUANTIDADE_ESTOQUE,0) FROM PRODUTO WHERE ID = ?", BigDecimal.class, p.getId());
    }
}
