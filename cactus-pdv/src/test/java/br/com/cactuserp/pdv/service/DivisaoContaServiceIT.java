package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.StatusContaAberta;
import br.com.cactuserp.pdv.entity.StatusParteConta;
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

/**
 * Salão de ponta a ponta no schema {@code cactus_pdv_e2e}: taxa de serviço, divisão por itens (cupom por parte),
 * partes iguais/valor com troco por parte, transferência e junção. Cria as mesas 951-953 e liga PERMITE_MESAS só
 * durante o teste; limpa tudo no fim.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class DivisaoContaServiceIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired ContaAbertaService contaService;
    @Autowired DivisaoContaService divisao;
    @Autowired IntegracaoContaPdvService integracao;
    @Autowired VendaService vendaService;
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
    TipoPagamento dinheiro;
    TipoPagamento pix;
    String permiteMesasAntes;
    String permiteAvulsaAntes;

    @BeforeEach
    void preparar() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO () VALUES ()");
        }
        permiteMesasAntes = jdbc.queryForObject("SELECT PERMITE_MESAS FROM LOJA_CONFIGURACAO LIMIT 1", String.class);
        permiteAvulsaAntes = jdbc.queryForObject("SELECT PERMITE_MESA_AVULSA FROM LOJA_CONFIGURACAO LIMIT 1", String.class);
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_MESAS='S', PERMITE_MESA_AVULSA='S', TAXA_SERVICO_PADRAO='S', "
                + "TAXA_SERVICO_PERCENTUAL=10");
        operador = semearOperador("caixa.tatiane", "O");
        gerente = semearOperador("gerente.marcos", "G");
        if (caixaRepo.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME, DATA_CADASTRO) VALUES ('CAIXA 01', CURDATE())");
        }
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'",
                caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-SALAO");
        sessao.iniciarSessao(mov);
        produto = produtoRepo.findAll().stream()
                .filter(p -> p.getValorVenda() != null && p.getValorVenda().compareTo(new BigDecimal("5")) > 0
                        && p.getValorVenda().compareTo(new BigDecimal("50")) < 0)
                .findFirst().orElseGet(this::semearProduto);
        dinheiro = semearForma("01", "DINHEIRO");
        pix = semearForma("17", "PIX");
    }

    private PdvOperador semearOperador(String login, String nivel) {
        return operadorRepo.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadorRepo.findByLogin(login).orElseThrow();
        });
    }

    private Produto semearProduto() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = 9000005", Integer.class) == 0) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) VALUES ('TIPO IT')");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('GRUPO IT')");
            try {
                importador.importarProduto(new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                        "{\"id\": 9000005, \"nome\": \"PRODUTO IT DIVISAO\", \"descricaoPdv\": \"IT DIVISAO\", "
                                + "\"produtoUnidadeSigla\": \"UN\", \"valorVenda\": 10.00, "
                                + "\"quantidadeEstoque\": 100, \"situacao\": \"ATIVO\"}"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        Long id = jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = 9000005", Long.class);
        return produtoRepo.findById(id).orElseThrow();
    }

    private TipoPagamento semearForma(String codigo, String descricao) {
        return formaRepo.findAll().stream().filter(f -> codigo.equals(f.getCodigo())).findFirst().orElseGet(() -> {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, PERMITE_TROCO, CODIGO_PAGAMENTO_NFCE) "
                    + "VALUES (?, ?, ?, ?)", codigo, descricao, "01".equals(codigo) ? "S" : "N", codigo);
            return formaRepo.findById(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class)).orElseThrow();
        });
    }

    @AfterEach
    void limpar() {
        try {
            vendaService.buscarCupomAberto(mov).ifPresent(vendaService::cancelarCupom);
            fechamentoService.fecharMovimento(mov, mov.getValorFundoInicial(), gerente);
        } catch (RuntimeException e) {
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", mov.getId());
        } finally {
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
        jdbc.update("UPDATE PDV_VENDA_DETALHE SET ID_CONTA_ABERTA_ITEM = NULL WHERE ID_CONTA_ABERTA_ITEM IS NOT NULL");
        jdbc.update("UPDATE PDV_VENDA_CABECALHO SET ID_CONTA_ABERTA = NULL WHERE ID_CONTA_ABERTA IS NOT NULL");
        jdbc.update("UPDATE CONTA_ABERTA_ITEM SET ID_CONTA_ABERTA_PARTE = NULL");
        jdbc.update("DELETE FROM CONTA_ABERTA_PARTE");
        jdbc.update("DELETE FROM CONTA_ABERTA_ITEM");
        jdbc.update("DELETE FROM CONTA_ABERTA");
        jdbc.update("DELETE FROM MESA WHERE NUMERO BETWEEN 951 AND 953");
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_MESAS=?, PERMITE_MESA_AVULSA=?", permiteMesasAntes, permiteAvulsaAntes);
    }

    private ContaAberta mesaComItens(int numero, int... quantidades) {
        jdbc.update("INSERT INTO MESA (NUMERO, SETOR, CAPACIDADE, SITUACAO) VALUES (?, 'TESTE', 4, 'A')", numero);
        ContaAberta c = contaService.abrirContaMesa(numero, operador);
        for (int q : quantidades) {
            contaService.lancarItem(contaService.buscarComItens(c.getId()).orElseThrow(), produto,
                    new BigDecimal(q), null, null, operador);
        }
        return contaService.buscarComItens(c.getId()).orElseThrow();
    }

    @Test
    void taxaDeServicoNasceLigadaPodeSerDesligadaEEntraNoTotal() {
        ContaAberta c = mesaComItens(951, 2);
        BigDecimal itens = produto.getValorVenda().multiply(new BigDecimal("2"));
        BigDecimal taxa = DivisaoContaCalculador.taxaServico(itens, new BigDecimal("10"));
        assertThat(c.cobraTaxaServico()).isTrue();
        assertThat(c.getValorTaxaServico()).isEqualByComparingTo(taxa);
        assertThat(c.getValorTotal()).isEqualByComparingTo(itens.add(taxa));

        c = contaService.definirTaxaServico(c.getId(), false);
        assertThat(c.getValorTaxaServico()).isEqualByComparingTo("0");
        assertThat(c.getValorTotal()).isEqualByComparingTo(itens);
    }

    @Test
    void divisaoPorItensGeraUmCuponsPorParteSemDuplicarItemEFechaAConta() {
        ContaAberta c = mesaComItens(951, 1, 2, 3);
        List<Long> ids = c.getItens().stream().map(ContaAbertaItem::getId).toList();
        BigDecimal totalConta = c.getValorTotal();

        ContaAbertaParte a = divisao.criarParteItens(c.getId(), "Ana", ids.subList(0, 2), operador);
        // item já alocado não vai para outra parte, nem pode ser cancelado ou transferido
        assertThatThrownBy(() -> divisao.criarParteItens(c.getId(), "Bia", ids.subList(1, 3), operador))
                .isInstanceOf(IllegalStateException.class);
        ContaAbertaItem alocado = contaService.buscarComItens(c.getId()).orElseThrow().getItens().get(0);
        assertThatThrownBy(() -> contaService.cancelarItem(alocado, operador, "x"))
                .isInstanceOf(IllegalStateException.class);
        ContaAbertaParte b = divisao.criarParteItens(c.getId(), "Bia", ids.subList(2, 3), operador);

        // taxa rateada: a soma das partes = total da conta, centavo a centavo
        assertThat(a.getValorTotal().add(b.getValorTotal())).isEqualByComparingTo(totalConta);

        PdvVendaCabecalho cupomA = integracao.importarParteParaCupom(a.getId());
        assertThat(cupomA.getValorTotalDocumento()).isEqualByComparingTo(a.getValorTotal());
        PdvVendaCabecalho fechadaA = vendaService.finalizarVenda(cupomA,
                List.of(new VendaService.PagamentoLancado(dinheiro, a.getValorTotal().add(new BigDecimal("10")))));
        integracao.vincularAposFinalizar(fechadaA);
        sessao.limparCupom();
        assertThat(contaService.buscarComItens(c.getId()).orElseThrow().getStatus()).isEqualTo(StatusContaAberta.A);

        PdvVendaCabecalho cupomB = integracao.importarParteParaCupom(b.getId());
        assertThat(cupomB.getValorTotalDocumento()).isEqualByComparingTo(b.getValorTotal());
        PdvVendaCabecalho fechadaB = vendaService.finalizarVenda(cupomB,
                List.of(new VendaService.PagamentoLancado(pix, b.getValorTotal())));
        integracao.vincularAposFinalizar(fechadaB);
        sessao.limparCupom();

        ContaAberta final_ = contaService.buscarComItens(c.getId()).orElseThrow();
        assertThat(final_.getStatus()).isEqualTo(StatusContaAberta.F);
        assertThat(divisao.listarPartes(c.getId())).allMatch(p -> p.getStatus() == StatusParteConta.F);
        // item vendido uma vez só: cada item da conta aparece em exatamente um detalhe de venda
        Integer duplicados = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT ID_CONTA_ABERTA_ITEM FROM PDV_VENDA_DETALHE "
                + "WHERE ID_CONTA_ABERTA_ITEM IS NOT NULL GROUP BY ID_CONTA_ABERTA_ITEM HAVING COUNT(*) > 1) x", Integer.class);
        assertThat(duplicados).isZero();
    }

    @Test
    void cancelarCupomDaParteDevolveAParteParaPendente() {
        ContaAberta c = mesaComItens(951, 1, 1);
        List<Long> ids = c.getItens().stream().map(ContaAbertaItem::getId).toList();
        ContaAbertaParte a = divisao.criarParteItens(c.getId(), "Ana", ids.subList(0, 1), operador);
        PdvVendaCabecalho cupom = integracao.importarParteParaCupom(a.getId());
        assertThat(divisao.listarPartes(c.getId()).get(0).getStatus()).isEqualTo(StatusParteConta.A);
        // enquanto no caixa, a parte não pode ser estornada nem reimportada
        assertThatThrownBy(() -> divisao.estornarParte(a.getId(), operador, null, null))
                .isInstanceOf(IllegalStateException.class);
        PdvVendaCabecalho recarregado = vendaService.buscarCupomAberto(mov).orElseThrow();
        vendaService.cancelarCupom(recarregado);
        integracao.liberarSeImportada(recarregado);
        sessao.limparCupom();
        assertThat(divisao.listarPartes(c.getId()).get(0).getStatus()).isEqualTo(StatusParteConta.P);
        divisao.estornarParte(a.getId(), operador, null, null);
        assertThat(divisao.listarPartes(c.getId())).isEmpty();
        assertThat(contaService.buscarComItens(c.getId()).orElseThrow().getItens())
                .allMatch(ContaAbertaItem::estaAtivoELivre);
    }

    @Test
    void partesIguaisComTrocoPorParteFecharNumCupomUnicoComAsFormasDeCadaParte() {
        ContaAberta c = mesaComItens(952, 3);
        List<ContaAbertaParte> partes = divisao.dividirIgualmente(c.getId(), 3, operador);
        assertThat(partes.stream().map(ContaAbertaParte::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(c.getValorTotal());

        // fechar com parte pendente é recusado
        assertThatThrownBy(() -> integracao.importarParaCupom(c.getId())).isInstanceOf(IllegalStateException.class);

        ContaAbertaParte p1 = divisao.receberParte(partes.get(0).getId(), dinheiro.getId(),
                partes.get(0).getValorTotal().add(new BigDecimal("20")));
        assertThat(p1.getValorTroco()).isEqualByComparingTo("20");
        // PIX não aceita troco: tem que ser exato
        assertThatThrownBy(() -> divisao.receberParte(partes.get(1).getId(), pix.getId(),
                partes.get(1).getValorTotal().add(BigDecimal.ONE))).isInstanceOf(IllegalArgumentException.class);
        divisao.receberParte(partes.get(1).getId(), pix.getId(), null);
        divisao.receberParte(partes.get(2).getId(), pix.getId(), null);

        PdvVendaCabecalho cupom = integracao.importarParaCupom(c.getId());
        assertThat(cupom.getValorTotalDocumento()).isEqualByComparingTo(c.getValorTotal());
        List<VendaService.PagamentoLancado> pgtos = divisao.pagamentosParciais(c.getId()).stream()
                .map(p -> new VendaService.PagamentoLancado(
                        formaRepo.findById(p.getIdTipoPagamento()).orElseThrow(), p.getValorTotal())).toList();
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(cupom, pgtos);
        integracao.vincularAposFinalizar(fechada);
        sessao.limparCupom();

        assertThat(contaService.buscarComItens(c.getId()).orElseThrow().getStatus()).isEqualTo(StatusContaAberta.F);
        assertThat(divisao.listarPartes(c.getId())).allMatch(p -> p.getStatus() == StatusParteConta.F
                && fechada.getId().equals(p.getIdPdvVendaCabecalho()));
    }

    @Test
    void valorLivreNaoPodeExcederOSaldoESomaPrecisaFecharAConta() {
        ContaAberta c = mesaComItens(952, 2);
        BigDecimal total = c.getValorTotal();
        assertThatThrownBy(() -> divisao.criarParteValor(c.getId(), "X", total.add(BigDecimal.ONE), operador))
                .isInstanceOf(IllegalArgumentException.class);
        ContaAbertaParte v = divisao.criarParteValor(c.getId(), "Carlos", new BigDecimal("10.00"), operador);
        divisao.receberParte(v.getId(), dinheiro.getId(), new BigDecimal("10.00"));
        // sobrou saldo sem parte: a conta não fecha
        assertThatThrownBy(() -> integracao.importarParaCupom(c.getId())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não fecha");
        // estorno de parte recebida devolve o valor ao saldo
        divisao.estornarParte(v.getId(), operador, null, null);
        assertThat(divisao.saldoADividir(contaService.buscarComItens(c.getId()).orElseThrow())).isEqualByComparingTo(total);
    }

    @Test
    void transferirItensEJuntarContas() {
        ContaAberta a = mesaComItens(951, 1, 1);
        ContaAberta b = mesaComItens(953, 1);
        ContaAbertaItem mover = a.getItens().get(0);
        contaService.transferirItens(a.getId(), List.of(mover.getId()), b.getId());
        a = contaService.buscarComItens(a.getId()).orElseThrow();
        b = contaService.buscarComItens(b.getId()).orElseThrow();
        assertThat(a.getItens()).hasSize(1);
        assertThat(b.getItens()).hasSize(2);
        assertThat(b.getValorTotal()).isGreaterThan(a.getValorTotal());

        ContaAberta unida = contaService.juntarContas(b.getId(), a.getId(), operador);
        assertThat(unida.getItens()).hasSize(3);
        assertThat(contaService.buscarComItens(a.getId()).orElseThrow().getStatus()).isEqualTo(StatusContaAberta.X);
        // a mesa de origem ficou livre
        assertThat(contaService.listarContasAtivasPorTipo(br.com.cactuserp.pdv.entity.TipoContaAberta.M)).hasSize(1);
    }
}
