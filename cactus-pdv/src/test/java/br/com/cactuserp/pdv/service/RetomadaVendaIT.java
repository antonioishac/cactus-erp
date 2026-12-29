package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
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
 * Retomada de venda após queda: a venda em andamento já é persistida item a item (cupom status A). Simula a queda
 * descartando TODO o estado em memória (sessão) e prova, contra o schema {@code cactus_pdv_e2e}, que o cupom, os
 * itens e o total são recuperados no "reinício", que dá para continuar vendendo nele e que ele finaliza normalmente.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class RetomadaVendaIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired VendaService vendaService;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;

    @Autowired OrcamentoErpService orcamentos;
    @Autowired MontadorPayloadErp montador;
    @org.springframework.test.context.bean.override.mockito.MockitoBean ErpSincronizacaoClient erp;

    PdvOperador operador;
    PdvOperador gerente;
    PdvMovimento mov;
    Produto produto;

    @BeforeEach
    void abrir() {
        operador = semear("caixa.tatiane", "O");
        gerente = semear("gerente.marcos", "G");
        if (caixaRepo.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME) VALUES ('CAIXA IT 1')");
        }
        PdvCaixa caixa = caixaRepo.findAllByOrderByNomeAsc().get(0);
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ? AND STATUS_MOVIMENTO <> 'F'", caixa.getId());
        mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-RETOMADA");
        sessao.iniciarSessao(mov);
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

    private TipoPagamento semearDinheiro() {
        return formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseGet(() -> {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, TEF, PERMITE_TROCO, CODIGO_PAGAMENTO_NFCE) "
                    + "VALUES ('01', 'DINHEIRO', 'N', 'S', '01')");
            return formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseThrow();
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
    void vendaEmAndamentoSobreviveAQuedaEPodeSerRetomadaEFinalizada() {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, produto, new BigDecimal("2"));
        Long id = cupom.getId();
        BigDecimal totalAntes = total(id);

        // "queda de energia": some todo o estado em memória
        sessao.limparCupom();

        // "reabertura": o PDV procura cupom A no movimento e oferece retomar
        PdvVendaCabecalho recuperado = vendaService.buscarCupomAberto(mov).orElseThrow();
        assertThat(recuperado.getId()).isEqualTo(id);
        var itens = vendaService.listarDetalhes(recuperado).stream().filter(d -> d.getCancelado() == SimNao.N).toList();
        assertThat(itens).hasSize(1);
        assertThat(itens.get(0).getQuantidade()).isEqualByComparingTo("2");
        assertThat(recuperado.getValorTotalDocumento()).isEqualByComparingTo(totalAntes);
        assertThat(vendaService.abrirCupomSeNaoExistir(mov).getId()).as("não abre cupom novo, reutiliza").isEqualTo(id);

        // continua vendendo no cupom retomado e finaliza
        sessao.setCupomAtivo(recuperado);
        vendaService.adicionarItem(recuperado, produto, new BigDecimal("1"));
        BigDecimal total = total(id);
        assertThat(total).isGreaterThan(totalAntes);
        TipoPagamento dinheiro = semearDinheiro();
        PdvVendaCabecalho fechada = vendaService.finalizarVenda(recuperado,
                List.of(new VendaService.PagamentoLancado(dinheiro, total)));
        assertThat(fechada.getStatusVenda().name()).isEqualTo("F");
        assertThat(vendaService.buscarCupomAberto(mov)).isEmpty();
    }

    @Test
    void vendaEmEsperaLiberaOCaixaEVoltaIntacta() {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        sessao.setCupomAtivo(cupom);
        vendaService.adicionarItem(cupom, produto, new BigDecimal("2"));
        vendaService.colocarEmEspera(cupom, "senhora de azul");

        assertThat(vendaService.buscarCupomAberto(mov)).isEmpty();
        assertThat(fechamentoService.temCupomAberto(mov)).isTrue();
        assertThat(vendaService.listarEmEspera()).extracting(PdvVendaCabecalho::getId).contains(cupom.getId());

        PdvVendaCabecalho proximo = vendaService.abrirCupomSeNaoExistir(mov);
        assertThat(proximo.getId()).isNotEqualTo(cupom.getId());

        PdvVendaCabecalho volta = vendaService.retomarDaEspera(cupom.getId(), mov);
        assertThat(vendaService.buscarCupomAberto(mov).orElseThrow().getId()).isEqualTo(volta.getId());
        assertThat(vendaService.listarDetalhes(volta)).hasSize(1);
        assertThat(vendaService.listarEmEspera()).extracting(PdvVendaCabecalho::getId).doesNotContain(volta.getId());
    }

    @Test
    void preVendaDoBalcaoViraVendaEmOutroCaixa() {
        jdbc.update("INSERT INTO PDV_CAIXA (NOME) SELECT 'CAIXA IT 2' FROM DUAL "
                + "WHERE NOT EXISTS (SELECT 1 FROM PDV_CAIXA WHERE NOME = 'CAIXA IT 2')");
        PdvCaixa outro = caixaRepo.findAll().stream().filter(c -> "CAIXA IT 2".equals(c.getNome())).findFirst().orElseThrow();
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID_PDV_CAIXA = ?", outro.getId());
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
        vendaService.colocarEmEspera(cupom, "balcão");
        PdvMovimento caixa2 = movimentoService.abrirMovimento(gerente, outro, gerente, BigDecimal.ZERO, "PDV-RETOMADA-2");
        try {
            vendaService.retomarDaEspera(cupom.getId(), caixa2);
            assertThat(vendaService.buscarCupomAberto(caixa2).orElseThrow().getId()).isEqualTo(cupom.getId());
            assertThat(fechamentoService.temCupomAberto(mov)).isFalse();
        } finally {
            vendaService.buscarCupomAberto(caixa2).ifPresent(vendaService::cancelarCupom);
            jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO = 'F' WHERE ID = ?", caixa2.getId());
        }
    }

    @Test
    void orcamentoDoErpEntraComPrecoCombinadoEVoltaAoErpSeOCupomForCancelado() throws Exception {
        jdbc.update("UPDATE PRODUTO SET ID_ERP = 9000003 WHERE ID = ? AND ID_ERP IS NULL", produto.getId());
        Long idErp = jdbc.queryForObject("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class, produto.getId());
        var resposta = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.Map.of(
                "id", 5, "vendedorId", 7, "vendedorNome", "Ana", "valorTotal", 17,
                "itens", List.of(java.util.Map.of("produtoId", idErp, "quantidade", 2, "valorUnitario", 10, "valorDesconto", 3))));
        org.mockito.Mockito.when(erp.post(org.mockito.ArgumentMatchers.contains("/reservar"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new com.fasterxml.jackson.databind.ObjectMapper().readTree(resposta));
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);

        cupom = orcamentos.importar(new OrcamentoErpService.Orcamento(5, "", "Ana", 7L, null, null, new BigDecimal("17"), List.of()),
                cupom);

        assertThat(total(cupom.getId())).isEqualByComparingTo("17");
        assertThat(montador.venda(cupom.getId())).containsEntry("vendedorId", 7L);
        vendaService.cancelarCupom(cupom);
        orcamentos.devolverReservasCanceladas();
        org.mockito.Mockito.verify(erp).post(org.mockito.ArgumentMatchers.contains("/liberar"), org.mockito.ArgumentMatchers.any());
        assertThat(jdbc.queryForObject("SELECT ID_ORCAMENTO_ERP FROM PDV_VENDA_CABECALHO WHERE ID = ?", Long.class,
                cupom.getId())).isNull();
    }

    private BigDecimal total(Long id) {
        return jdbc.queryForObject("SELECT COALESCE(VALOR_TOTAL_DOCUMENTO,0) FROM PDV_VENDA_CABECALHO WHERE ID = ?", BigDecimal.class, id);
    }
}
