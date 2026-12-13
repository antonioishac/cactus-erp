package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.service.tef.TefAlertaPendencia;
import br.com.cactuserp.pdv.service.tef.TefComprovanteService;
import br.com.cactuserp.pdv.service.tef.TefPendenciaService;
import javafx.beans.property.SimpleStringProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Operações TEF na frente de caixa (Ctrl+T): alerta e "resolver agora" das pendências, reimpressão do último
 * comprovante e lista das transações do dia com reimpressão. Toda chamada a banco/impressora roda em thread de
 * fundo; a lógica (textos, regras) está em {@link TefPendenciaService}, {@link TefComprovanteService} e
 * {@link TefAlertaPendencia} (testados sem JavaFX).
 */
@Component
public class TefOperacoesController {

    private static final Logger LOGGER = LoggerFactory.getLogger(TefOperacoesController.class);
    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final TefPendenciaService pendenciaService;
    private final TefComprovanteService comprovanteService;
    private final SessaoPdv sessaoPdv;

    public TefOperacoesController(TefPendenciaService pendenciaService, TefComprovanteService comprovanteService,
                                  SessaoPdv sessaoPdv) {
        this.pendenciaService = pendenciaService;
        this.comprovanteService = comprovanteService;
        this.sessaoPdv = sessaoPdv;
    }

    /** Lê o alerta em segundo plano e entrega na thread da UI (falha de banco vira alerta nulo, nunca derruba a tela). */
    public void atualizarAlerta(Consumer<TefAlertaPendencia> naUi) {
        emFundo(pendenciaService::alerta, naUi, ex -> LOGGER.warn("Falha ao consultar pendências TEF", ex));
    }

    /** "Resolver agora": resolve as pendentes e informa o resultado. */
    public void resolverAgora(Window dono, Runnable aoTerminar) {
        emFundo(() -> {
            int restantes = pendenciaService.resolverAgora();
            return new Object[]{restantes, pendenciaService.alerta()};
        }, r -> {
            TefAlertaPendencia alerta = (TefAlertaPendencia) r[1];
            if (alerta.visivel()) {
                aviso(dono, Alert.AlertType.WARNING, "Ainda há pendências TEF.\n\n" + alerta.texto()
                        + "\n\nTransações muito recentes são reavaliadas automaticamente em instantes. "
                        + "Se persistir, confira a maquininha/host e chame o suporte.");
            } else {
                aviso(dono, Alert.AlertType.INFORMATION, "Pendências TEF resolvidas.");
            }
            aoTerminar.run();
        }, ex -> {
            LOGGER.error("Falha ao resolver pendências TEF", ex);
            aviso(dono, Alert.AlertType.ERROR, "Não foi possível resolver agora: " + ex.getMessage());
            aoTerminar.run();
        });
    }

    /** Menu de operações TEF: pendências + reimpressão + lista do dia. */
    public void abrir(Window dono) {
        PdvCaixa caixa = sessaoPdv.getCaixaAtual();
        if (caixa == null) {
            aviso(dono, Alert.AlertType.WARNING, "Abra o movimento de caixa para usar as operações TEF.");
            return;
        }
        Dialog<Void> dialog = new Dialog<>();
        if (dono != null) {
            dialog.initOwner(dono);
        }
        dialog.setTitle("Operações TEF");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Label lblPendencias = new Label("Verificando pendências...");
        lblPendencias.setWrapText(true);
        Button btnResolver = new Button("Resolver agora");
        btnResolver.setDisable(true);
        Button btnUltimo = new Button("Reimprimir último comprovante");
        Button btnSelecionada = new Button("Reimprimir selecionada");
        btnSelecionada.setDisable(true);
        Label lblStatus = new Label();

        TableView<PdvTefTransacao> tabela = new TableView<>();
        tabela.setPrefSize(720, 300);
        tabela.getColumns().add(coluna("Hora", 80, t -> t.getDataCriacao() != null ? t.getDataCriacao().format(HORA) : ""));
        tabela.getColumns().add(coluna("Cupom", 70, t -> String.valueOf(t.getIdPdvVendaCabecalho())));
        tabela.getColumns().add(coluna("Tipo", 80, t -> t.getTipo() != null ? t.getTipo().name() : ""));
        tabela.getColumns().add(coluna("Valor", 100, t -> MOEDA.format(t.getValor())));
        tabela.getColumns().add(coluna("Parc.", 50, t -> String.valueOf(t.getParcelas())));
        tabela.getColumns().add(coluna("Situação", 110, t -> t.getSituacao().name()));
        tabela.getColumns().add(coluna("NSU", 120, t -> t.getNsu() != null ? t.getNsu() : ""));
        tabela.getSelectionModel().selectedItemProperty().addListener((o, a, t) ->
                btnSelecionada.setDisable(t == null || !TefComprovanteService.temComprovante(t)));

        Runnable recarregar = () -> {
            emFundo(pendenciaService::alerta, a -> {
                lblPendencias.setText(a.visivel() ? a.texto() : "Nenhuma transação TEF pendente.");
                btnResolver.setDisable(!a.podeResolver());
            }, ex -> lblPendencias.setText("Não foi possível consultar pendências: " + ex.getMessage()));
            emFundo(() -> comprovanteService.transacoesDoDia(caixa, LocalDate.now()),
                    lista -> tabela.getItems().setAll(lista),
                    ex -> lblStatus.setText("Não foi possível listar as transações: " + ex.getMessage()));
        };

        btnResolver.setOnAction(e -> {
            btnResolver.setDisable(true);
            resolverAgora(dialog.getDialogPane().getScene().getWindow(), recarregar);
        });
        btnUltimo.setOnAction(e -> reimprimir(lblStatus, () -> comprovanteService.reimprimirUltimo(caixa)));
        btnSelecionada.setOnAction(e -> {
            PdvTefTransacao t = tabela.getSelectionModel().getSelectedItem();
            if (t != null) {
                reimprimir(lblStatus, () -> comprovanteService.reimprimirTransacao(caixa, t.getId()));
            }
        });

        VBox conteudo = new VBox(10, lblPendencias, btnResolver, new HBox(8, btnUltimo, btnSelecionada),
                new Label("Transações do dia (caixa " + caixa.getId() + ")"), tabela, lblStatus);
        conteudo.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(conteudo);
        recarregar.run();
        dialog.showAndWait();
    }

    private void reimprimir(Label lblStatus, Callable<Integer> acao) {
        lblStatus.setText("Imprimindo...");
        emFundo(acao, vias -> lblStatus.setText(vias == 0
                        ? "Nenhum comprovante para reimprimir."
                        : "Reimpressão enviada (" + vias + " via(s)). Confira a impressora."),
                ex -> {
                    LOGGER.error("Falha na reimpressão de comprovante TEF", ex);
                    lblStatus.setText("Falha ao reimprimir: " + ex.getMessage());
                });
    }

    private static TableColumn<PdvTefTransacao, String> coluna(String titulo, double largura,
                                                                java.util.function.Function<PdvTefTransacao, String> f) {
        TableColumn<PdvTefTransacao, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(largura);
        c.setCellValueFactory(cd -> new SimpleStringProperty(f.apply(cd.getValue())));
        return c;
    }

    private static void aviso(Window dono, Alert.AlertType tipo, String msg) {
        Alert a = new Alert(tipo, msg);
        if (dono != null) {
            a.initOwner(dono);
        }
        a.setHeaderText("TEF");
        a.show();
    }

    private static <T> void emFundo(Callable<T> trabalho, Consumer<T> ok, Consumer<Throwable> erro) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return trabalho.call();
            }
        };
        task.setOnSucceeded(e -> ok.accept(task.getValue()));
        task.setOnFailed(e -> erro.accept(task.getException()));
        Thread.ofPlatform().daemon().name("tef-operacao").start(task);
    }
}
