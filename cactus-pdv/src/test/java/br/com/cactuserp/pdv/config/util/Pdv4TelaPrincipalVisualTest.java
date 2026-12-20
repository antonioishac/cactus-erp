package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.dto.ProdutoVenda;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Captura a tela principal do PDV (Pdv4.fxml) COM itens lançados em várias resoluções,
 * reproduzindo as cell/row factories do Pdv4Controller (sem Spring/banco).
 * Roda com {@code -Dtelas.saida=<pasta>}; sem a propriedade, é ignorado.
 */
class Pdv4TelaPrincipalVisualTest {

    private static final NumberFormat BRL = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));
    private static final int[][] RESOLUCOES = {{1366, 768}, {1280, 1024}, {1920, 1080}, {1100, 700}};

    @Test
    @SuppressWarnings("unchecked")
    void capturaComItens() throws Exception {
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

        for (int[] r : RESOLUCOES) {
            CompletableFuture<String> feito = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    Path fxml = Path.of("src/main/resources/fxml/Pdv4.fxml");
                    String texto = Files.readString(fxml, StandardCharsets.UTF_8)
                            .replaceAll("\\sfx:controller=\"[^\"]*\"", "")
                            .replaceAll("\\s(onAction|onKeyPressed)=\"[^\"]*\"", "");
                    FXMLLoader loader = new FXMLLoader();
                    loader.setLocation(fxml.toUri().toURL());
                    Parent raiz = loader.load(new ByteArrayInputStream(texto.getBytes(StandardCharsets.UTF_8)));
                    Map<String, Object> ns = loader.getNamespace();
                    TableView<ProdutoVenda> tabela = (TableView<ProdutoVenda>) ns.get("tabelaItens");
                    Node vazia = (Node) ns.get("areaVazia");
                    vazia.setVisible(false);
                    vazia.setManaged(false);
                    tabela.setVisible(true);
                    tabela.setManaged(true);
                    configurarTabela(ns, tabela);
                    ((Label) ns.get("lblTotal")).setText("R$ 187,45");
                    ((Label) ns.get("lblTotalMeta")).setText("7 itens · 13 unidades");

                    Scene cena = new Scene(raiz, r[0], r[1]);
                    cena.getStylesheets().add(Path.of("src/main/resources/fxml/styles/CactusPdv.css").toUri().toString());
                    if (Boolean.getBoolean("telas.escuro")) {
                        cena.getPreferences().setColorScheme(javafx.application.ColorScheme.DARK);
                    }
                    PdvResponsivo.instalar((javafx.scene.layout.Region) raiz);
                    Stage stage = new Stage();
                    stage.setScene(cena);
                    stage.show();
                    tabela.getSelectionModel().select(2);
                    Platform.runLater(() -> Platform.runLater(() -> {
                        try {
                            WritableImage img = cena.snapshot(null);
                            BufferedImage buf = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                            for (int x = 0; x < buf.getWidth(); x++) {
                                for (int y = 0; y < buf.getHeight(); y++) {
                                    buf.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                                }
                            }
                            ImageIO.write(buf, "png", new File(saida, (Boolean.getBoolean("telas.escuro") ? "escuro-" : "") + "pdv4-" + Integer.getInteger("telas.itens", 7) + "i-" + r[0] + "x" + r[1] + ".png"));
                            stage.close();
                            feito.complete("ok");
                        } catch (Throwable t) {
                            feito.complete("falha: " + t);
                        }
                    }));
                } catch (Throwable t) {
                    t.printStackTrace();
                    feito.complete("nao renderizou: " + t);
                }
            });
            System.out.println("PDV4 " + r[0] + "x" + r[1] + " -> " + feito.get(30, TimeUnit.SECONDS));
        }
    }

    @SuppressWarnings("unchecked")
    private void configurarTabela(Map<String, Object> ns, TableView<ProdutoVenda> tabela) {
        TableColumn<ProdutoVenda, String> seq = (TableColumn<ProdutoVenda, String>) ns.get("seqColumn");
        TableColumn<ProdutoVenda, String> prod = (TableColumn<ProdutoVenda, String>) ns.get("produtoColumn");
        TableColumn<ProdutoVenda, String> qtd = (TableColumn<ProdutoVenda, String>) ns.get("qtdColumn");
        TableColumn<ProdutoVenda, String> unit = (TableColumn<ProdutoVenda, String>) ns.get("vlrUnidadeColumn");
        TableColumn<ProdutoVenda, String> total = (TableColumn<ProdutoVenda, String>) ns.get("vlrTotalColumn");
        seq.setCellValueFactory(new PropertyValueFactory<>("item"));
        prod.setCellValueFactory(new PropertyValueFactory<>("descricao"));
        qtd.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getQtde().stripTrailingZeros().toPlainString().replace('.', ',')));
        unit.setCellValueFactory(p -> new SimpleStringProperty("u"));
        total.setCellValueFactory(p -> new SimpleStringProperty("t"));
        prod.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String d, boolean empty) {
                super.updateItem(d, empty);
                ProdutoVenda pv = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || d == null || pv == null) {
                    setText(null);
                    setGraphic(null);
                } else if (pv.estaEmFaixaAtacado()) {
                    Label nome = new Label(d);
                    nome.setStyle("-fx-text-fill: #1f5a2b; -fx-font-weight: bold; -fx-font-size: 15px;");
                    Label badge = new Label(pv.getRotuloFaixa());
                    badge.getStyleClass().add("pdv-badge-atacado-mini");
                    HBox box = new HBox(8, nome, badge);
                    box.setAlignment(Pos.CENTER_LEFT);
                    setText(null);
                    setGraphic(box);
                } else {
                    setText(d);
                    setGraphic(null);
                }
            }
        });
        unit.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String u, boolean empty) {
                super.updateItem(u, empty);
                ProdutoVenda pv = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || pv == null) {
                    setText(null);
                    setGraphic(null);
                } else if (pv.estaEmFaixaAtacado()) {
                    Label de = new Label("de " + BRL.format(pv.getPrecoVarejoOriginal()));
                    de.getStyleClass().add("pdv-celula-de-preco");
                    Label por = new Label("por " + BRL.format(pv.getValorUnitario()));
                    por.getStyleClass().add("pdv-celula-por-preco");
                    VBox box = new VBox(2, de, por);
                    box.setAlignment(Pos.CENTER_RIGHT);
                    setGraphic(box);
                } else {
                    Label v = new Label(BRL.format(pv.getValorUnitario()));
                    v.getStyleClass().add("pdv-celula-valor-unitario");
                    setGraphic(v);
                }
            }
        });
        total.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String u, boolean empty) {
                super.updateItem(u, empty);
                ProdutoVenda pv = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || pv == null) {
                    setText(null);
                    setGraphic(null);
                } else if (pv.estaEmFaixaAtacado()) {
                    Label t = new Label(BRL.format(pv.getValorTotal()));
                    t.getStyleClass().add("pdv-celula-total-atacado");
                    Label e = new Label("economia " + BRL.format(pv.calcularEconomia()));
                    e.getStyleClass().add("pdv-celula-economia");
                    VBox box = new VBox(2, t, e);
                    box.setAlignment(Pos.CENTER_RIGHT);
                    setGraphic(box);
                } else {
                    Label t = new Label(BRL.format(pv.getValorTotal()));
                    t.getStyleClass().add("pdv-celula-total-varejo");
                    setGraphic(t);
                }
            }
        });
        tabela.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(ProdutoVenda item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("pdv-tabela-linha-cancelada", "pdv-tabela-linha-atacado");
                if (empty || item == null) return;
                if (item.isCancelado()) getStyleClass().add("pdv-tabela-linha-cancelada");
                else if (item.estaEmFaixaAtacado()) getStyleClass().add("pdv-tabela-linha-atacado");
            }
        });
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        var todos = FXCollections.observableArrayList(
                pv("1", "ARROZ TIPO 1 5KG", "2", "24.90", null),
                pv("2", "FEIJAO CARIOCA 1KG", "3", "8.49", null),
                pv("3", "REFRIGERANTE COLA 2L", "6", "6.50", "9.00"),
                pv("4", "LEITE INTEGRAL 1L", "1", "5.99", null),
                pv("5", "CAFE TORRADO MOIDO 500G", "1", "17.90", null),
                cancelado(pv("6", "BISCOITO RECHEADO 140G", "1", "3.49", null)),
                pv("7", "SABAO EM PO 1,6KG", "1", "22.90", null));
        int max = Integer.getInteger("telas.itens", 7);
        tabela.setItems(FXCollections.observableArrayList(todos.subList(0, Math.min(max, todos.size()))));
    }

    private ProdutoVenda pv(String item, String desc, String qtd, String unit, String varejo) {
        BigDecimal q = new BigDecimal(qtd);
        BigDecimal u = new BigDecimal(unit);
        ProdutoVenda p = new ProdutoVenda(item, "789" + item, desc, q, u, q.multiply(u), false);
        if (varejo != null) {
            p.setRotuloFaixa("ATACADO");
            p.setPrecoVarejoOriginal(new BigDecimal(varejo));
        }
        return p;
    }

    private ProdutoVenda cancelado(ProdutoVenda p) {
        p.setCancelado(true);
        return p;
    }
}
