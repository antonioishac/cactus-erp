package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.QuiosqueModo;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.config.util.AutorizacaoGerencialDialog;
import br.com.cactuserp.pdv.config.util.FormaterCurrency;
import br.com.cactuserp.pdv.config.util.TefProgressoDialog;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.service.EmissaoFiscalService;
import br.com.cactuserp.pdv.service.ImpressaoService;
import br.com.cactuserp.pdv.service.LoginService;
import br.com.cactuserp.pdv.service.QuiosqueService;
import br.com.cactuserp.pdv.service.VendaService;
import br.com.cactuserp.pdv.service.VendaService.PagamentoLancado;
import br.com.cactuserp.pdv.service.tef.TefComprovanteService;
import br.com.cactuserp.pdv.service.tef.TefProgressoModel;
import br.com.cactuserp.pdv.service.tef.VendaTefOrquestrador;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Autoatendimento: o cliente passa os produtos no leitor e paga com cartão ou PIX. Remover item,
 * desistir da compra, vender item restrito e sair do quiosque pedem gerente/supervisor.
 */
@Component
public class QuiosqueController {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuiosqueController.class);

    @FXML private TextField tfLeitura;
    @FXML private Label lbMensagem;
    @FXML private Label lbTotal;
    @FXML private ListView<PdvVendaDetalhe> listaItens;
    @FXML private HBox boxPagamentos;
    @FXML private Button btRemover;
    @FXML private Button btDesistir;

    private final SessaoPdv sessaoPdv;
    private final StageManager stageManager;
    private final QuiosqueModo quiosqueModo;
    private final QuiosqueService quiosqueService;
    private final VendaService vendaService;
    private final VendaTefOrquestrador orquestrador;
    private final EmissaoFiscalService emissaoFiscalService;
    private final ImpressaoService impressaoService;
    private final TefComprovanteService comprovanteService;
    private final LoginService loginService;
    private final int tefTimeoutSegundos;

    public QuiosqueController(SessaoPdv sessaoPdv, StageManager stageManager, QuiosqueModo quiosqueModo,
                              QuiosqueService quiosqueService, VendaService vendaService,
                              VendaTefOrquestrador orquestrador, EmissaoFiscalService emissaoFiscalService,
                              ImpressaoService impressaoService, TefComprovanteService comprovanteService,
                              LoginService loginService,
                              @Value("${cactus.pdv.tef.hiperlink.timeout-transacao-segundos:120}") int tefTimeoutSegundos) {
        this.sessaoPdv = sessaoPdv;
        this.stageManager = stageManager;
        this.quiosqueModo = quiosqueModo;
        this.quiosqueService = quiosqueService;
        this.vendaService = vendaService;
        this.orquestrador = orquestrador;
        this.emissaoFiscalService = emissaoFiscalService;
        this.impressaoService = impressaoService;
        this.comprovanteService = comprovanteService;
        this.loginService = loginService;
        this.tefTimeoutSegundos = tefTimeoutSegundos;
    }

    @FXML
    private void initialize() {
        listaItens.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(PdvVendaDetalhe item, boolean vazio) {
                super.updateItem(item, vazio);
                setText(vazio || item == null ? null : String.format("%s   x %s   R$ %s",
                        item.getProduto().getDescricaoPdv(),
                        item.getQuantidade().stripTrailingZeros().toPlainString().replace('.', ','),
                        FormaterCurrency.fieldFormated(item.getValorTotalItem())));
            }
        });
        // o leitor de código de barras digita no campo: o foco volta para ele sempre
        tfLeitura.focusedProperty().addListener((obs, antes, agora) -> {
            if (!agora && tfLeitura.getScene() != null && tfLeitura.getScene().getWindow().isFocused()) {
                Platform.runLater(tfLeitura::requestFocus);
            }
        });
        montarPagamentos();
        iniciarCompra();
    }

    /** Retoma um cupom que ficou aberto (queda de energia, fechamento do programa). */
    public void iniciarCompra() {
        sessaoPdv.limparCupom();
        vendaService.buscarCupomAberto(sessaoPdv.getMovimentoAtivo()).ifPresent(sessaoPdv::setCupomAtivo);
        atualizar();
        mensagem("Passe o primeiro produto no leitor.");
        Platform.runLater(tfLeitura::requestFocus);
    }

    private void montarPagamentos() {
        List<TipoPagamento> formas = quiosqueService.formasDePagamento();
        boxPagamentos.getChildren().clear();
        for (TipoPagamento forma : formas) {
            Button botao = new Button(forma.getDescricao());
            botao.getStyleClass().add("quiosque-pagar");
            botao.setFocusTraversable(false);
            botao.setOnAction(e -> pagar(forma));
            boxPagamentos.getChildren().add(botao);
        }
        if (formas.isEmpty()) {
            boxPagamentos.getChildren().add(new Label("Pagamento com cartão/PIX não configurado neste terminal."));
        }
    }

    @FXML
    private void lerCodigo() {
        String codigo = tfLeitura.getText();
        tfLeitura.clear();
        if (codigo == null || codigo.isBlank()) {
            return;
        }
        try {
            QuiosqueService.Leitura leitura = quiosqueService.ler(sessaoPdv.getCaixaAtual(), codigo);
            mensagem(leitura.mensagem());
            boolean liberado = leitura.situacao() == QuiosqueService.Situacao.LIBERADO
                    || leitura.situacao() == QuiosqueService.Situacao.EXIGE_ATENDENTE
                    && autorizar(leitura.mensagem());
            if (liberado) {
                PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(sessaoPdv.getMovimentoAtivo());
                sessaoPdv.setCupomAtivo(cupom);
                vendaService.adicionarItem(cupom, leitura.produto(), leitura.quantidade());
                atualizar();
                mensagem(leitura.produto().getDescricaoPdv());
            }
        } catch (Exception e) {
            LOGGER.error("Falha ao registrar o produto '{}'", codigo, e);
            mensagem("Não foi possível registrar o produto. Chame o atendente.");
        }
    }

    @FXML
    private void removerItem() {
        PdvVendaDetalhe item = listaItens.getSelectionModel().getSelectedItem();
        if (item == null) {
            mensagem("Toque no item que deseja remover.");
            return;
        }
        if (autorizar("Remover " + item.getProduto().getDescricaoPdv())) {
            vendaService.cancelarItem(item);
            atualizar();
            mensagem("Item removido.");
        }
        tfLeitura.requestFocus();
    }

    @FXML
    private void desistir() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        if (cupom != null && autorizar("Cancelar toda a compra")) {
            vendaService.cancelarCupom(cupom);
            iniciarCompra();
            mensagem("Compra cancelada.");
        }
        tfLeitura.requestFocus();
    }

    @FXML
    private void sair() {
        if (autorizar("Sair do autoatendimento e abrir o PDV completo")) {
            quiosqueModo.suspender();
            stageManager.showPdv4Scene();
        } else {
            tfLeitura.requestFocus();
        }
    }

    private boolean autorizar(String motivo) {
        return AutorizacaoGerencialDialog.pedir(loginService, motivo).isPresent();
    }

    private void pagar(TipoPagamento forma) {
        PdvVendaCabecalho cupom = vendaService.buscarCupomAberto(sessaoPdv.getMovimentoAtivo()).orElse(null);
        if (cupom == null || cupom.getValorTotalDocumento() == null || cupom.getValorTotalDocumento().signum() <= 0) {
            mensagem("Passe os produtos antes de pagar.");
            return;
        }
        sessaoPdv.setCupomAtivo(cupom);
        TefProgressoModel progresso = new TefProgressoModel(tefTimeoutSegundos);
        List<PagamentoLancado> pagamentos = List.of(new PagamentoLancado(forma, cupom.getValorTotalDocumento()));
        TefProgressoDialog.executar(tfLeitura.getScene().getWindow(), progresso,
                () -> orquestrador.finalizar(cupom, pagamentos, progresso),
                this::concluir,
                erro -> {
                    LOGGER.error("Pagamento não concluído no quiosque", erro);
                    mensagem("Pagamento não concluído: " + erro.getMessage());
                    tfLeitura.requestFocus();
                });
    }

    /** A venda já está paga e gravada: falha de nota ou impressão não a desfaz. */
    private void concluir(PdvVendaCabecalho venda) {
        try {
            emissaoFiscalService.emitir(sessaoPdv.getCaixaAtual(), venda);
        } catch (Exception e) {
            LOGGER.error("Erro na emissão fiscal do cupom #{}", venda.getId(), e);
        }
        try {
            comprovanteService.imprimirDaVenda(sessaoPdv.getCaixaAtual(), venda.getId());
            impressaoService.imprimirCupom(sessaoPdv.getCaixaAtual(), venda);
        } catch (Exception e) {
            LOGGER.error("Falha ao imprimir o cupom #{}", venda.getId(), e);
        }
        iniciarCompra();
        mensagem("Pagamento aprovado. Obrigado! Retire o seu cupom.");
    }

    private void atualizar() {
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        List<PdvVendaDetalhe> itens = cupom == null ? List.of() : vendaService.listarDetalhes(cupom).stream()
                .filter(d -> d.getCancelado() != SimNao.S)
                .toList();
        listaItens.getItems().setAll(itens);
        if (!itens.isEmpty()) {
            listaItens.scrollTo(itens.size() - 1);
        }
        BigDecimal total = itens.stream().map(PdvVendaDetalhe::getValorTotalItem).reduce(BigDecimal.ZERO, BigDecimal::add);
        lbTotal.setText("R$ " + FormaterCurrency.fieldFormated(total));
        btRemover.setDisable(itens.isEmpty());
        btDesistir.setDisable(itens.isEmpty());
        boxPagamentos.setDisable(itens.isEmpty());
    }

    private void mensagem(String texto) {
        lbMensagem.setText(texto);
    }
}
