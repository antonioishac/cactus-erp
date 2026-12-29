package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.PdvCaixaRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.service.fiscal.NfceConfigFactory;
import br.com.cactuserp.pdv.service.fiscal.TransmissorNfce;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Integração contra o MySQL LOCAL de teste do PDV ({@code cactus_pdv_e2e}; a trava {@code GuardaSchemaTeste} impede o schema real), sempre em
 * transação revertida ao fim de cada teste — nada fica no banco. Não roda no
 * {@code mvn test} padrão (sufixo IT, fora do padrão do Surefire); rodar com
 * {@code -Dtest=CancelamentoVendaServiceIT}, banco no ar e {@code DB_PASSWORD}
 * definido. A SEFAZ é simulada pela porta {@link TransmissorNfce} (CStat 135, ou
 * 218 quando a justificativa contém "REJEITAR") — nunca a SEFAZ real; a
 * configuração (certificado/cadeia) também é simulada.
 *
 * <p>Semeia o próprio turno e as vendas (um recibo e a venda das NFC-e) dentro da transação do teste.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
@Transactional
class CancelamentoVendaServiceIT {

    private static final String JUSTIFICATIVA = "Cliente desistiu da compra no caixa";

    @Autowired private CancelamentoVendaService service;
    @Autowired private VendaService vendaService;
    @Autowired private PdvMovimentoService movimentoService;
    @Autowired private ImportadorCadastroErp importador;
    @Autowired private SessaoPdv sessao;
    @Autowired private PdvCaixaRepository caixaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private TipoPagamentoRepository formaRepository;
    @Autowired private PdvVendaCabecalhoRepository cabecalhoRepository;
    @Autowired private PdvOperadorRepository operadorRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @MockitoBean private TransmissorNfce transmissor;
    @MockitoBean private NfceConfigFactory configFactory;

    private PdvOperador operador;
    private PdvOperador gerente;
    private long caixaId;
    private long vendaRecibo;
    private long vendaNfce;
    private long itemNfce;

    @BeforeEach
    void preparar() {
        semearVendas();
        when(transmissor.cancelar(anyString(), any(), anyString(), any())).thenAnswer(i -> {
            String justificativa = i.getArgument(2);
            return justificativa.contains("REJEITAR")
                    ? new TransmissorNfce.RetornoEvento(false, "218", "NF-e ja esta cancelada na base de dados da SEFAZ", null, null)
                    : new TransmissorNfce.RetornoEvento(true, "135", "Evento registrado e vinculado a NF-e", "135260000999888", "<procEventoNFe/>");
        });
    }

    @AfterEach
    void encerrarSessao() {
        sessao.limparCupom();
        sessao.encerrarSessao();
    }

    private void semearVendas() {
        operador = semearOperador("caixa.tatiane", "O");
        gerente = semearOperador("gerente.marcos", "G");
        if (caixaRepository.count() == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME, DATA_CADASTRO) VALUES ('CAIXA 01', CURDATE())");
        }
        PdvCaixa caixa = caixaRepository.findAllByOrderByNomeAsc().get(0);
        caixaId = caixa.getId();
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO='F' WHERE (ID_PDV_CAIXA=? OR ID_PDV_OPERADOR=?) "
                + "AND STATUS_MOVIMENTO<>'F'", caixaId, operador.getId());
        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO () VALUES ()");
        }
        PdvMovimento mov = movimentoService.abrirMovimento(operador, caixa, gerente, new BigDecimal("50.00"), "PDV-CANCEL");
        sessao.iniciarSessao(mov);
        Produto produto = semearProduto();
        vendaRecibo = vender(mov, produto, BigDecimal.ONE);
        vendaNfce = vender(mov, produto, new BigDecimal("16"));
        em.flush();
        itemNfce = jdbc.queryForObject("SELECT MIN(ID) FROM PDV_VENDA_DETALHE WHERE ID_PDV_VENDA_CABECALHO=?",
                Long.class, vendaNfce);
        em.clear();
        operador = operadorRepository.findById(operador.getId()).orElseThrow();
        gerente = operadorRepository.findById(gerente.getId()).orElseThrow();
    }

    /** Venda em dinheiro com duas linhas (a segunda com adicional, para não agrupar). */
    private long vender(PdvMovimento mov, Produto produto, BigDecimal quantidade) {
        PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(mov);
        vendaService.adicionarItem(cupom, produto, quantidade);
        vendaService.adicionarItemComOpcoes(cupom, produto, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(BigDecimal.ONE, "Extra"));
        cupom = cabecalhoRepository.findById(cupom.getId()).orElseThrow();
        var dinheiro = formaRepository.findAll().stream().filter(f -> f.ehDinheiro()).findFirst().orElseGet(() -> {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, CODIGO_PAGAMENTO_NFCE) VALUES ('001', 'DINHEIRO', '01')");
            return formaRepository.findById(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class)).orElseThrow();
        });
        vendaService.finalizarVenda(cupom,
                List.of(new VendaService.PagamentoLancado(dinheiro, cupom.getValorTotalDocumento())));
        sessao.limparCupom();
        return cupom.getId();
    }

    private PdvOperador semearOperador(String login, String nivel) {
        return operadorRepository.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadorRepository.findByLogin(login).orElseThrow();
        });
    }

    private Produto semearProduto() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = 9000004", Integer.class) == 0) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) VALUES ('TIPO IT')");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('GRUPO IT')");
            try {
                importador.importarProduto(new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                        "{\"id\": 9000004, \"nome\": \"PRODUTO IT CANCELA\", \"descricaoPdv\": \"IT CANCELA\", "
                                + "\"produtoUnidadeSigla\": \"UN\", \"valorVenda\": 10.00, "
                                + "\"quantidadeEstoque\": 100, \"situacao\": \"ATIVO\"}"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        Long id = jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = 9000004", Long.class);
        return produtoRepository.findById(id).orElseThrow();
    }

    @Test
    void cancelaReciboDevolvendoEstoqueEGravandoAuditoria() {
        int itensAtivos = jdbc.queryForObject("SELECT COUNT(*) FROM PDV_VENDA_DETALHE WHERE ID_PDV_VENDA_CABECALHO=? AND CANCELADO='N'",
                Integer.class, vendaRecibo);
        int reentradasAntes = reentradas(vendaRecibo);

        PdvVendaCabecalho cancelada = service.cancelar(venda(vendaRecibo), JUSTIFICATIVA, operador, gerente);

        assertThat(cancelada.getStatusVenda()).isEqualTo(StatusVenda.C);
        assertThat(cancelada.getValorCancelado()).isEqualByComparingTo(cancelada.getValorFinal());
        assertThat(cancelada.getJustificativaCancelamento()).isEqualTo(JUSTIFICATIVA);
        assertThat(cancelada.getGerenteCancelamento().getId()).isEqualTo(gerente.getId());
        assertThat(cancelada.getProtocoloCancelamento()).isNull();
        em.flush();
        assertThat(reentradas(vendaRecibo) - reentradasAntes).isEqualTo(itensAtivos);
        String colunas = jdbc.queryForObject("SELECT CONCAT(STATUS_VENDA,'|',DATA_CANCELAMENTO,'|',ID_GERENTE_CANCELAMENTO) "
                + "FROM PDV_VENDA_CABECALHO WHERE ID=?", String.class, vendaRecibo);
        assertThat(colunas).isEqualTo("C|" + LocalDate.now() + "|" + gerente.getId());

        assertThatThrownBy(() -> service.cancelar(venda(vendaRecibo), JUSTIFICATIVA, operador, gerente))
                .hasMessageContaining("Só vendas finalizadas");
    }

    @Test
    void reentradaDescontaOQueJaFoiDevolvido() {
        // Item de 16 un. com 5 já devolvidas: só 11 voltam no cancelamento.
        jdbc.update("INSERT INTO PDV_DEVOLUCAO (ID_PDV_VENDA_CABECALHO, ID_PDV_VENDA_DETALHE, QUANTIDADE_DEVOLVIDA, VALOR_DEVOLVIDO, "
                + "ID_OPERADOR, ID_GERENTE_AUTORIZADOR, DATA_DEVOLUCAO, HORA_DEVOLUCAO) VALUES (?,?,5,1,?,?,CURDATE(),'10:00:00')",
                vendaNfce, itemNfce, operador.getId(), gerente.getId());
        service.cancelar(venda(vendaNfce), JUSTIFICATIVA, operador, gerente);
        em.flush();
        BigDecimal reentrou = jdbc.queryForObject("SELECT QUANTIDADE FROM ESTOQUE_MOVIMENTO WHERE ID_PDV_VENDA_DETALHE=? "
                + "AND TIPO_MOVIMENTO='D' ORDER BY ID DESC LIMIT 1", BigDecimal.class, itemNfce);
        assertThat(reentrou).isEqualByComparingTo("11");
    }

    @Test
    void exigeGerenteEJustificativaValida() {
        assertThatThrownBy(() -> service.cancelar(venda(vendaRecibo), JUSTIFICATIVA, operador, null))
                .hasMessageContaining("autorização gerencial");
        assertThatThrownBy(() -> service.cancelar(venda(vendaRecibo), "curta", operador, gerente))
                .hasMessageContaining("entre 15 e 255");
    }

    @Test
    void bloqueiaComTurnoFechado() {
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO='F' WHERE ID=(SELECT ID_PDV_MOVIMENTO FROM PDV_VENDA_CABECALHO WHERE ID=?)", vendaRecibo);
        em.clear();
        assertThatThrownBy(() -> service.cancelar(venda(vendaRecibo), JUSTIFICATIVA, operador, gerente))
                .hasMessageContaining("turno desta venda já foi fechado");
    }

    @Test
    void emissaoPendenteViraStatusFiscalC() {
        jdbc.update("UPDATE PDV_VENDA_CABECALHO SET STATUS_FISCAL='P' WHERE ID=?", vendaRecibo);
        em.clear();
        assertThat(service.cancelar(venda(vendaRecibo), JUSTIFICATIVA, operador, gerente).getStatusFiscal()).isEqualTo("C");
    }

    @Test
    void nfceAutorizadaCanceladaNaSefazGravaProtocolo() {
        prepararNfce(LocalTime.now().minusMinutes(5));
        PdvVendaCabecalho cancelada = service.cancelar(venda(vendaNfce), JUSTIFICATIVA, operador, gerente);
        assertThat(cancelada.getStatusVenda()).isEqualTo(StatusVenda.C);
        assertThat(cancelada.getProtocoloCancelamento()).isEqualTo("135260000999888");
    }

    @Test
    void sefazRejeitandoNadaMudaNoPdv() {
        prepararNfce(LocalTime.now().minusMinutes(5));
        assertThatThrownBy(() -> service.cancelar(venda(vendaNfce), "REJEITAR este cancelamento de teste", operador, gerente))
                .hasMessageContaining("CStat=218");
        String status = jdbc.queryForObject("SELECT STATUS_VENDA FROM PDV_VENDA_CABECALHO WHERE ID=?", String.class, vendaNfce);
        assertThat(status).isEqualTo("F");
        assertThat(reentradas(vendaNfce)).isZero();
    }

    @Test
    void nfceSemCnpjDoEmitenteEhBloqueada() {
        prepararNfce(LocalTime.now().minusMinutes(5));
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET CNPJ=NULL");
        assertThatThrownBy(() -> service.cancelar(venda(vendaNfce), JUSTIFICATIVA, operador, gerente))
                .hasMessageContaining("CNPJ do emitente");
    }

    @Test
    void nfceForaDoPrazoEhBloqueada() {
        prepararNfce(LocalTime.now().minusMinutes(31));
        assertThatThrownBy(() -> service.cancelar(venda(vendaNfce), JUSTIFICATIVA, operador, gerente))
                .hasMessageContaining("Prazo de 30 minutos");
    }

    private void prepararNfce(LocalTime horaVenda) {
        jdbc.update("UPDATE PDV_VENDA_CABECALHO SET STATUS_FISCAL='E', TIPO_OPERACAO='NFC', "
                        + "CHAVE_ACESSO_FISCAL='35260812345678000199650010000001231234567890', DATA_VENDA=?, HORA_VENDA=? WHERE ID=?",
                LocalDate.now(), horaVenda.format(DateTimeFormatter.ofPattern("HH:mm:ss")), vendaNfce);
        jdbc.update("DELETE FROM PDV_CONFIGURACAO WHERE ID_PDV_CAIXA = ?", caixaId);
        jdbc.update("INSERT INTO PDV_CONFIGURACAO (ID_PDV_CAIXA, NFCE_HABILITADA, NFCE_AMBIENTE, NFCE_SERIE, NFCE_PROXIMO_NUMERO) "
                + "VALUES (?, 'S', '2', 5, 200)", caixaId);
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET CNPJ='12345678000199'");
        em.clear();
    }

    private int reentradas(long vendaId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ESTOQUE_MOVIMENTO e JOIN PDV_VENDA_DETALHE d ON d.ID=e.ID_PDV_VENDA_DETALHE "
                + "WHERE d.ID_PDV_VENDA_CABECALHO=? AND e.TIPO_MOVIMENTO='D'", Integer.class, vendaId);
    }

    private PdvVendaCabecalho venda(long id) {
        return cabecalhoRepository.findById(id).orElseThrow();
    }
}
