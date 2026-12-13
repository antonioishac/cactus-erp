package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.tef.TefProgressoModel;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Janela de progresso da transação TEF. A transação roda numa thread de fundo ({@link Task}) — a UI nunca bloqueia.
 * Mostra a etapa atual (do {@link TefProgressoModel}), o tempo restante da etapa e um botão de cancelar que apenas
 * <b>solicita</b> o cancelamento (honrado entre etapas, com desfazimento das aprovadas). A janela não pode ser fechada
 * pelo operador enquanto a operação roda — fechar no meio deixaria cobrança sem controle.
 */
public final class TefProgressoDialog {

    private TefProgressoDialog() {}

    /**
     * Executa {@code trabalho} em segundo plano exibindo o progresso; {@code aoConcluir}/{@code aoFalhar} rodam na
     * thread da UI depois de fechar a janela.
     */
    public static <T> void executar(Window dono, TefProgressoModel modelo, Callable<T> trabalho,
                                    Consumer<T> aoConcluir, Consumer<Throwable> aoFalhar) {
        Stage stage = new Stage(StageStyle.UTILITY);
        if (dono != null) {
            stage.initOwner(dono);
        }
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle("Pagamento com cartão / PIX");
        stage.setResizable(false);
        stage.setOnCloseRequest(e -> e.consume());

        ProgressIndicator indicador = new ProgressIndicator();
        indicador.setPrefSize(56, 56);
        Label lblMensagem = new Label(modelo.mensagem());
        lblMensagem.setWrapText(true);
        lblMensagem.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        Label lblTempo = new Label(modelo.textoTempo());
        lblTempo.setWrapText(true);
        Label lblCancelamento = new Label();
        lblCancelamento.setWrapText(true);
        lblCancelamento.setStyle("-fx-text-fill: #b45309;");
        Button btnCancelar = new Button("Cancelar operação");
        btnCancelar.setOnAction(e -> {
            modelo.solicitarCancelamento();
            btnCancelar.setDisable(true);
            lblCancelamento.setText(modelo.textoCancelamento());
        });

        VBox raiz = new VBox(12, indicador, lblMensagem, lblTempo, lblCancelamento, btnCancelar);
        raiz.setAlignment(Pos.CENTER);
        raiz.setPadding(new Insets(24));
        raiz.setPrefWidth(460);
        stage.setScene(new Scene(raiz));

        modelo.observar(msg -> Platform.runLater(() -> lblMensagem.setText(msg)));
        Timeline relogio = new Timeline(new KeyFrame(Duration.millis(500), e -> lblTempo.setText(modelo.textoTempo())));
        relogio.setCycleCount(Animation.INDEFINITE);

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return trabalho.call();
            }
        };
        task.setOnSucceeded(e -> {
            relogio.stop();
            stage.close();
            aoConcluir.accept(task.getValue());
        });
        task.setOnFailed(e -> {
            relogio.stop();
            stage.close();
            aoFalhar.accept(task.getException());
        });

        relogio.play();
        stage.show();
        Thread t = Thread.ofPlatform().daemon().name("tef-transacao").unstarted(task);
        t.start();
    }
}
