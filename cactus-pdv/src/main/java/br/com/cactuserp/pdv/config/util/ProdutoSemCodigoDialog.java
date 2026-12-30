package br.com.cactuserp.pdv.config.util;

import java.util.function.Consumer;
import java.util.function.BiFunction;
import java.util.TreeSet;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import javafx.scene.layout.VBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.image.ImageView;
import javafx.scene.image.Image;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ContentDisplay;
import br.com.cactuserp.pdv.entity.Produto;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.TilePane;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;

/** Cartões grandes para o cliente tocar no produto que não tem código de barras. */
public final class ProdutoSemCodigoDialog {

    private ProdutoSemCodigoDialog() {
    }

    public static Optional<Produto> pedir(Window dono, List<Produto> produtos, Map<Long, String> categorias,
                                          BiFunction<Long, Consumer<Image>, Image> imagens) {
        Dialog<Produto> dialogo = new Dialog<>();
        dialogo.initOwner(dono);
        dialogo.setTitle("Produto sem código");
        dialogo.setHeaderText("Toque no seu produto. Se for por peso, coloque antes na balança.");

        TilePane cartoes = new TilePane(10, 10);
        cartoes.setPrefColumns(4);
        Map<Button, String> grupoDoCartao = new LinkedHashMap<>();
        for (Produto produto : produtos) {
            // preço primeiro: nome comprido é cortado no fim e não pode esconder o preço
            Button botao = new Button("R$ " + FormaterCurrency.fieldFormated(produto.getValorVenda())
                    + "\n" + produto.getDescricaoPdv());
            ImageView foto = new ImageView();
            foto.setFitWidth(120);
            foto.setFitHeight(90);
            foto.setPreserveRatio(true);
            foto.setImage(imagens.apply(produto.getId(), foto::setImage));
            botao.setGraphic(foto);
            botao.setContentDisplay(ContentDisplay.TOP);
            botao.setPrefSize(200, 215);
            botao.setWrapText(true);
            botao.setStyle("-fx-font-size: 18px;");
            botao.setFocusTraversable(false);
            botao.setOnAction(e -> {
                dialogo.setResult(produto);
                dialogo.close();
            });
            cartoes.getChildren().add(botao);
            grupoDoCartao.put(botao, categorias.get(produto.getId()));
        }
        ScrollPane rolagem = new ScrollPane(cartoes);
        rolagem.setPannable(true);
        rolagem.setPrefViewportWidth(830);
        rolagem.setPrefViewportHeight(430);

        FlowPane abas = new FlowPane(8, 8);
        abas.setPrefWrapLength(830);
        ToggleGroup selecao = new ToggleGroup();
        List<String> nomes = new ArrayList<>(new TreeSet<>(categorias.values()));
        nomes.add(0, null);
        for (String nome : nomes) {
            ToggleButton aba = new ToggleButton(nome == null ? "Todos" : nome);
            aba.setToggleGroup(selecao);
            aba.setSelected(nome == null);
            aba.setStyle("-fx-font-size: 18px; -fx-padding: 10 18;");
            aba.setFocusTraversable(false);
            // tocar de novo na aba ativa não pode deixar nenhuma marcada
            aba.setOnAction(e -> {
                aba.setSelected(true);
                cartoes.getChildren().setAll(grupoDoCartao.entrySet().stream()
                        .filter(c -> nome == null || nome.equals(c.getValue()))
                        .map(Map.Entry::getKey).toList());
                rolagem.setVvalue(0);
            });
            abas.getChildren().add(aba);
        }

        dialogo.getDialogPane().setContent(produtos.isEmpty()
                ? new Label("Nenhum produto sem código cadastrado. Chame o atendente.")
                : new VBox(10, abas, rolagem));
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        Button cancelar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL);
        cancelar.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-padding: 16 36;");
        javafx.scene.control.ButtonBar.setButtonUniformSize(cancelar, false); // a letra "(C)" entra depois e cortava
        dialogo.setResultConverter(botao -> null);
        return dialogo.showAndWait();
    }
}
