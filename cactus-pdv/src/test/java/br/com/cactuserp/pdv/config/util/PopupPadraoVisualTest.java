package br.com.cactuserp.pdv.config.util;

import javafx.application.Platform;
import javafx.scene.image.WritableImage;
import java.awt.image.BufferedImage;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Exige tela (JavaFX de verdade): roda só com {@code -Dpopup.visual=<pasta>}; grava os prints na pasta. */
class PopupPadraoVisualTest {

    @Test
    void padraoDeTecladoEVisual() throws Exception {
        String pasta = System.getProperty("popup.visual");
        assumeTrue(pasta != null, "informe -Dpopup.visual=<pasta> para rodar com tela");
        CompletableFuture<Void> iniciou = new CompletableFuture<>();
        try {
            Platform.startup(() -> iniciou.complete(null));
        } catch (IllegalStateException jaIniciado) {
            iniciou.complete(null);
        }
        iniciou.get(20, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);

        CompletableFuture<int[]> resultado = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                PopupPadrao.instalar();
                AtomicInteger confirmou = new AtomicInteger();
                TextField campo = new TextField();
                Button confirmar = new Button("CONFIRMAR (F2)");
                confirmar.setDefaultButton(true);
                confirmar.setOnAction(e -> confirmou.incrementAndGet());
                Button cancelar = new Button("CANCELAR (ESC)");
                VBox raiz = new VBox(10, new Label("Valor do desconto"), campo, confirmar, cancelar);
                raiz.setStyle("-fx-padding: 24;");
                Stage janela = new Stage();
                janela.initModality(Modality.APPLICATION_MODAL);
                janela.setTitle("Desconto no item");
                janela.setScene(new Scene(raiz, 520, 300));
                cancelar.setOnAction(e -> janela.close());
                janela.show();

                Platform.runLater(() -> {
                    try {
                        grava(janela.getScene(), pasta + "/popup-tela.png");
                        campo.requestFocus();
                        dispara(janela.getScene(), campo, KeyCode.F2);
                        int aposF2 = confirmou.get();
                        dispara(janela.getScene(), campo, KeyCode.ESCAPE);
                        int fechou = janela.isShowing() ? 0 : 1;

                        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, "Cancelar a venda inteira?", ButtonType.YES, ButtonType.NO);
                        alerta.setTitle("Confirmação");
                        alerta.setHeaderText("Cancelar venda");
                        alerta.show();
                        Platform.runLater(() -> {
                            try {
                                grava(alerta.getDialogPane().getScene(), pasta + "/popup-alerta.png");
                                dispara(alerta.getDialogPane().getScene(), null, KeyCode.N);
                                resultado.complete(new int[]{aposF2, fechou, alerta.getResult() == ButtonType.NO ? 1 : 0});
                            } catch (Throwable t) {
                                resultado.completeExceptionally(t);
                            }
                        });
                    } catch (Throwable t) {
                        resultado.completeExceptionally(t);
                    }
                });
            } catch (Throwable t) {
                resultado.completeExceptionally(t);
            }
        });
        int[] r = resultado.get(40, TimeUnit.SECONDS);
        assertThat(r[0]).as("F2 aciona o botão CONFIRMAR com o foco no campo").isEqualTo(1);
        assertThat(r[1]).as("ESC fecha a janela").isEqualTo(1);
        assertThat(r[2]).as("tecla N escolhe Não no Alert").isEqualTo(1);
    }

    private static void grava(Scene cena, String arquivo) throws Exception {
        WritableImage img = cena.snapshot(null);
        BufferedImage buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < buf.getWidth(); x++) {
            for (int y = 0; y < buf.getHeight(); y++) {
                buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", new File(arquivo));
    }

    private static void dispara(Scene cena, javafx.scene.Node alvo, KeyCode tecla) {
        javafx.scene.Node destino = alvo != null ? alvo : cena.getRoot();
        destino.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", tecla, false, false, false, false));
    }
}
