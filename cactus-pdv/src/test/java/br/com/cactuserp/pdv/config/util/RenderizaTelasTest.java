package br.com.cactuserp.pdv.config.util;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Só para olhar: desenha cada FXML do PDV (sem controller, sem dados) e grava um PNG por tela.
 * Roda com {@code -Dtelas.saida=<pasta sem espaços>}.
 */
class RenderizaTelasTest {

    /** CSS que o StageManager acrescenta à cena (não está no FXML). */
    private static final java.util.Map<String, java.util.List<String>> EXTRAS = java.util.Map.of(
            "AberturaComanda", java.util.List.of("salao-mesas.css"), "AberturaMesa", java.util.List.of("salao-mesas.css"),
            "ImportarContaSeletor", java.util.List.of("salao-mesas.css"), "CancelarItem", java.util.List.of("CactusPdv.css"),
            "IniciarMovimento", java.util.List.of("CactusPdv.css"), "PesquisaCliente", java.util.List.of("CactusPdv.css"),
            "Pdv4", java.util.List.of("CactusPdv.css"), "Quiosque", java.util.List.of("Quiosque.css"));


    @Test
    void renderiza() throws Exception {
        String saida = System.getProperty("telas.saida");
        assumeTrue(saida != null);
        CompletableFuture<Void> iniciou = new CompletableFuture<>();
        try {
            Platform.startup(() -> iniciou.complete(null));
        } catch (IllegalStateException jaIniciado) {
            iniciou.complete(null);
        }
        iniciou.get(20, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);

        Path pasta = Path.of("src/main/resources/fxml");
        try (var arquivos = Files.list(pasta)) {
            for (Path fxml : arquivos.filter(p -> p.toString().endsWith(".fxml")).sorted().toList()) {
                String nome = fxml.getFileName().toString().replace(".fxml", "");
                CompletableFuture<String> feito = new CompletableFuture<>();
                Platform.runLater(() -> {
                    try {
                        String texto = Files.readString(fxml, StandardCharsets.UTF_8)
                                .replaceAll("\\sfx:controller=\"[^\"]*\"", "")
                                .replaceAll("\\s(onAction|onKeyPressed|onKeyReleased|onKeyTyped|onMouseClicked|onMouseEntered|onMouseExited|onMousePressed|onMouseReleased|onSort|onScroll|onInputMethodTextChanged|onDragDetected|onTextChanged)=\"[^\"]*\"", "");
                        FXMLLoader loader = new FXMLLoader();
                        loader.setLocation(fxml.toUri().toURL());
                        Parent raiz = loader.load(new ByteArrayInputStream(texto.getBytes(StandardCharsets.UTF_8)));
                        double l = raiz.prefWidth(-1) > 0 ? raiz.prefWidth(-1) : 900;
                        double a = raiz.prefHeight(-1) > 0 ? raiz.prefHeight(-1) : 600;
                        Scene cena = new Scene(raiz, Math.min(l, 1920), Math.min(a, 1080));
                        for (String css : EXTRAS.getOrDefault(nome, java.util.List.of())) {
                            cena.getStylesheets().add(fxml.getParent().resolve("styles/" + css).toUri().toString());
                        }
                        javafx.stage.Stage stage = new javafx.stage.Stage();
                        stage.setScene(cena);
                        stage.show();
                        Platform.runLater(() -> {
                            try {
                                WritableImage img = cena.snapshot(null);
                                BufferedImage buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                                for (int x = 0; x < buf.getWidth(); x++) {
                                    for (int y = 0; y < buf.getHeight(); y++) {
                                        buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                                    }
                                }
                                ImageIO.write(buf, "png", new File(saida, nome + ".png"));
                                stage.close();
                                feito.complete("ok");
                            } catch (Throwable t) {
                                feito.complete("falha: " + t);
                            }
                        });
                    } catch (Throwable t) {
                        feito.complete("nao renderizou: " + t.getClass().getSimpleName() + " " + String.valueOf(t.getMessage()).split("\n")[0]);
                    }
                });
                System.out.println("TELA " + nome + " -> " + feito.get(30, TimeUnit.SECONDS));
            }
        }
    }
}
