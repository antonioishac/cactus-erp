package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SituacaoItemConta;
import br.com.cactuserp.pdv.service.ContaAbertaService;
import br.com.cactuserp.pdv.service.ProdutoService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.AnchorPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URL;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Controller da tela LancamentoComanda.fxml.
 *
 * <p>Tela cheia onde o operador bipa produtos pra uma comanda específica.
 * Estrutura praticamente idêntica ao LancamentoMesa mas adaptada pra
 * comanda (header mostra código + nome cliente, ESC volta às comandas).
 *
 * <h3>Atalhos de teclado</h3>
 * <ul>
 *   <li>ENTER no código  → lança item</li>
 *   <li>ENTER em qtd/obs → volta foco pro código</li>
 *   <li>↓ no código      → tabela (1º item selecionado)</li>
 *   <li>↑ no 1º item     → volta pro código</li>
 *   <li>F1               → cancelar item selecionado</li>
 *   <li>F3               → foco em qtd (seleciona)</li>
 *   <li>F11              → pesquisa de produto</li>
 *   <li>ESC              → volta às comandas</li>
 * </ul>
 */
@Component
public class LancamentoComandaController implements Initializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(LancamentoComandaController.class);
    private static final NumberFormat MOEDA =
            NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));

    private final StageManager stageManager;
    private final SessaoPdv sessaoPdv;
    private final ContaAbertaService contaService;
    private final ProdutoService produtoService;
    private final ContaSalaoAcoes acoes;

    @FXML private AnchorPane root;
    @FXML private Label lblTitulo;
    @FXML private Label lblSubtitulo;
    @FXML private Label lblOperador;
    @FXML private TextField tfCodigo;
    @FXML private TextField tfQuantidade;
    @FXML private TextField tfObservacao;
    @FXML private Label lblMensagem;

    @FXML private TableView<ContaAbertaItem> tabelaItens;
    @FXML private TableColumn<ContaAbertaItem, String> colSeq;
    @FXML private TableColumn<ContaAbertaItem, String> colDesc;
    @FXML private TableColumn<ContaAbertaItem, String> colObs;
    @FXML private TableColumn<ContaAbertaItem, String> colQtd;
    @FXML private TableColumn<ContaAbertaItem, String> colVlrU;
    @FXML private TableColumn<ContaAbertaItem, String> colTotal;
    @FXML private TableColumn<ContaAbertaItem, String> colHora;
    @FXML private TableColumn<ContaAbertaItem, String> colOp;

    @FXML private Label lblTotal;

    private final ObservableList<ContaAbertaItem> itens = FXCollections.observableArrayList();
    private Long idConta;
    private ContaAberta conta;

    private EventHandler<KeyEvent> filterTeclas;

    public LancamentoComandaController(StageManager stageManager,
                                        SessaoPdv sessaoPdv,
                                        ContaAbertaService contaService,
                                        ProdutoService produtoService,
                                    ContaSalaoAcoes acoes) {
        this.acoes = acoes;
        this.stageManager = stageManager;
        this.sessaoPdv = sessaoPdv;
        this.contaService = contaService;
        this.produtoService = produtoService;
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabela();

        tfCodigo.setOnAction(e -> lancarItem());

        tfQuantidade.setOnAction(e -> {
            tfCodigo.requestFocus();
            tfCodigo.selectAll();
        });

        tfObservacao.setOnAction(e -> {
            tfCodigo.requestFocus();
            tfCodigo.selectAll();
        });

        tfCodigo.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.DOWN && !itens.isEmpty()) {
                tabelaItens.requestFocus();
                tabelaItens.getSelectionModel().selectFirst();
                ev.consume();
            }
        });

        tabelaItens.setOnKeyPressed(ev -> {
            int idx = tabelaItens.getSelectionModel().getSelectedIndex();
            if (ev.getCode() == KeyCode.UP && idx == 0) {
                tfCodigo.requestFocus();
                tfCodigo.positionCaret(tfCodigo.getText() != null
                        ? tfCodigo.getText().length() : 0);
                ev.consume();
            }
        });

        tabelaItens.setItems(itens);
    }

    public void carregar(Long idConta) {
        this.idConta = idConta;
        acoes.atualizarOpcoes();
        recarregarConta();

        Platform.runLater(() -> {
            tfCodigo.requestFocus();
            tfCodigo.selectAll();
        });

        registrarAtalhosGlobais();
    }

    // ====================================================================
    //  Atalhos globais — filter no root
    // ====================================================================

    private void registrarAtalhosGlobais() {
        if (filterTeclas != null) {
            root.removeEventFilter(KeyEvent.KEY_PRESSED, filterTeclas);
        }

        filterTeclas = ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                desregistrarAtalhosGlobais();
                aoVoltar();
                ev.consume();
            } else if (ev.getCode() == KeyCode.F1) {
                aoCancelarItem();
                ev.consume();
            } else if (ev.getCode() == KeyCode.F2) {
                aoAcoesConta();
                ev.consume();
            } else if (ev.getCode() == KeyCode.F3) {
                tfQuantidade.requestFocus();
                tfQuantidade.selectAll();
                ev.consume();
            } else if (ev.getCode() == KeyCode.F11) {
                abrirPesquisaProduto();
                ev.consume();
            }
        };

        root.addEventFilter(KeyEvent.KEY_PRESSED, filterTeclas);
    }

    private void desregistrarAtalhosGlobais() {
        if (filterTeclas != null) {
            root.removeEventFilter(KeyEvent.KEY_PRESSED, filterTeclas);
            filterTeclas = null;
        }
    }

    // ====================================================================
    //  Carregamento de dados
    // ====================================================================

    private void recarregarConta() {
        Optional<ContaAberta> opt = contaService.buscarComItens(idConta);
        if (opt.isEmpty()) {
            new Alert(Alert.AlertType.ERROR,
                    "Comanda não encontrada.").showAndWait();
            aoVoltar();
            return;
        }
        conta = opt.get();

        // Header
        lblTitulo.setText("COMANDA " + (conta.getCodigoComanda() != null
                ? conta.getCodigoComanda() : "—"));

        StringBuilder sub = new StringBuilder();
        if (conta.getNomeClienteAvulso() != null
                && !conta.getNomeClienteAvulso().isBlank()) {
            sub.append("Cliente: ").append(conta.getNomeClienteAvulso());
        }
        if (conta.getHoraAbertura() != null) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append("Aberta às ").append(conta.getHoraAbertura().substring(0,
                    Math.min(5, conta.getHoraAbertura().length())));
        }
        lblSubtitulo.setText(sub.toString());

        if (sessaoPdv.getOperadorAtual() != null
                && sessaoPdv.getOperadorAtual().getColaborador() != null) {
            lblOperador.setText("Operador: "
                    + sessaoPdv.getOperadorAtual().getColaborador().getNome());
        }

        itens.setAll(conta.getItens());
        lblTotal.setText(formatarMoeda(conta.getValorTotal()));
    }

    private void configurarTabela() {
        colSeq.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getItem() != null
                        ? String.valueOf(c.getValue().getItem()) : ""));

        colDesc.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDescricao() != null
                        ? c.getValue().getDescricao() : ""));

        colObs.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getObservacao() != null
                        ? c.getValue().getObservacao() : ""));

        colQtd.setCellValueFactory(c -> new SimpleStringProperty(
                formatarQtd(c.getValue().getQuantidade())));

        colVlrU.setCellValueFactory(c -> new SimpleStringProperty(
                formatarMoeda(c.getValue().getValorUnitario())));

        colTotal.setCellValueFactory(c -> new SimpleStringProperty(
                formatarMoeda(c.getValue().getValorTotal())));

        colHora.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getHoraLancamento() != null
                        ? c.getValue().getHoraLancamento().substring(
                                0, Math.min(5, c.getValue().getHoraLancamento().length()))
                        : ""));

        colOp.setCellValueFactory(c -> {
            String nome = "";
            if (c.getValue().getOperadorLancamento() != null
                    && c.getValue().getOperadorLancamento().getColaborador() != null) {
                nome = c.getValue().getOperadorLancamento().getColaborador().getNome();
            }
            return new SimpleStringProperty(nome);
        });

        tabelaItens.setRowFactory(tv -> new TableRow<ContaAbertaItem>() {
            @Override
            protected void updateItem(ContaAbertaItem item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("sm-item-cancelado");
                if (!empty && item != null && item.getSituacao() == SituacaoItemConta.C) {
                    getStyleClass().add("sm-item-cancelado");
                }
            }
        });

        tabelaItens.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    // ====================================================================
    //  Ações
    // ====================================================================

    private void lancarItem() {
        String codigo = tfCodigo.getText() != null ? tfCodigo.getText().trim() : "";
        if (codigo.isEmpty()) return;

        BigDecimal qtd = lerQuantidade();
        if (qtd == null) return;

        Optional<ProdutoService.LeituraCodigo> lido = produtoService.buscarPorCodigoBarras(codigo);
        Optional<Produto> prodOpt = lido.map(ProdutoService.LeituraCodigo::produto);
        if (lido.isPresent()) {
            qtd = qtd.multiply(lido.get().fator());
        }

        if (prodOpt.isEmpty() && codigo.matches("\\d+")) {
            try {
                prodOpt = produtoService.buscarPorCodigoBalanca(Integer.valueOf(codigo));
            } catch (NumberFormatException ignored) {}
        }

        if (prodOpt.isEmpty()) {
            mostrarMensagem("Produto não encontrado: " + codigo, true);
            tfCodigo.selectAll();
            return;
        }

        try {
            String obs = tfObservacao.getText() != null
                    ? tfObservacao.getText().trim() : null;
            if (obs != null && obs.isEmpty()) obs = null;

            var opcoes = acoes.escolherOpcoes(prodOpt.get());
            if (opcoes.isEmpty()) {
                mostrarMensagem("Lançamento cancelado", true);
                tfCodigo.requestFocus();
                return;
            }

            contaService.lancarItem(conta, prodOpt.get(), qtd, null, obs,
                    sessaoPdv.getOperadorAtual(), opcoes.get(), false);

            tfCodigo.clear();
            tfQuantidade.setText("1");
            tfObservacao.clear();

            mostrarMensagem("Item lançado: " + prodOpt.get().getDescricaoPdv(), false);
            recarregarConta();
            tfCodigo.requestFocus();
        } catch (Exception ex) {
            LOGGER.error("Falha ao lançar item", ex);
            mostrarMensagem("Erro: " + ex.getMessage(), true);
        }
    }

    private BigDecimal lerQuantidade() {
        String q = tfQuantidade.getText() != null ? tfQuantidade.getText().trim() : "";
        if (q.isEmpty()) q = "1";
        try {
            BigDecimal v = new BigDecimal(q.replace(",", "."));
            if (v.signum() <= 0) {
                mostrarMensagem("Quantidade deve ser positiva", true);
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            mostrarMensagem("Quantidade inválida", true);
            return null;
        }
    }

    @FXML
    private void aoAcoesConta() {
        acoes.abrirMenu(idConta, () -> {
            recarregarConta();
            tfCodigo.requestFocus();
        });
    }

    @FXML
    private void aoCancelarItem() {
        ContaAbertaItem sel = tabelaItens.getSelectionModel().getSelectedItem();
        if (sel == null) {
            mostrarMensagem("Selecione um item da tabela", true);
            return;
        }
        if (sel.getSituacao() == SituacaoItemConta.C) {
            mostrarMensagem("Item já está cancelado", true);
            return;
        }

        // cancelar item já lançado exige gerente/supervisor (diálogo existente de autorização)
        Optional<br.com.cactuserp.pdv.entity.PdvOperador> autorizador =
                acoes.autorizar("Cancelar item lançado exige autorização de Gerente ou Supervisor.");
        if (autorizador.isEmpty()) return;

        TextInputDialog dlg = new TextInputDialog();
        dlg.setTitle("Cancelar item");
        dlg.setHeaderText("Cancelar: " + sel.getDescricao());
        dlg.setContentText("Motivo (opcional):");
        Optional<String> motivoOpt = dlg.showAndWait();
        if (motivoOpt.isEmpty()) return;

        try {
            contaService.cancelarItem(sel, sessaoPdv.getOperadorAtual(),
                    "[Aut: " + autorizador.get().getColaborador().getNome() + "] " + motivoOpt.get());
            mostrarMensagem("Item cancelado", false);
            recarregarConta();
            tfCodigo.requestFocus();
        } catch (Exception ex) {
            LOGGER.error("Falha ao cancelar item", ex);
            mostrarMensagem("Erro: " + ex.getMessage(), true);
        }
    }

    @FXML
    private void aoVoltar() {
        desregistrarAtalhosGlobais();
        stageManager.fecharLancamentoComanda();
    }

    private void abrirPesquisaProduto() {
        stageManager.showPesquisarProdutos(tfCodigo);
    }

    // ====================================================================
    //  Helpers
    // ====================================================================

    private void mostrarMensagem(String msg, boolean erro) {
        lblMensagem.setText(msg);
        lblMensagem.getStyleClass().removeAll("sm-mensagem-ok", "sm-mensagem-erro");
        lblMensagem.getStyleClass().add(erro ? "sm-mensagem-erro" : "sm-mensagem-ok");
    }

    private String formatarMoeda(BigDecimal v) {
        if (v == null) return "R$ 0,00";
        return MOEDA.format(v);
    }

    private String formatarQtd(BigDecimal q) {
        if (q == null) return "0";
        BigDecimal limpo = q.stripTrailingZeros();
        if (limpo.scale() <= 0) return limpo.toBigInteger().toString();
        return limpo.toPlainString().replace(".", ",");
    }
}
