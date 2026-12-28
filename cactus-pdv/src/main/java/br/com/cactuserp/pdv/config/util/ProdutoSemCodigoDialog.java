package br.com.cactuserp.pdv.config.util;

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

    public static Optional<Produto> pedir(Window dono, List<Produto> produtos) {
        Dialog<Produto> dialogo = new Dialog<>();
        dialogo.initOwner(dono);
        dialogo.setTitle("Produto sem código");
        dialogo.setHeaderText("Toque no seu produto. Se for por peso, coloque antes na balança.");

        TilePane cartoes = new TilePane(10, 10);
        cartoes.setPrefColumns(4);
        for (Produto produto : produtos) {
            Button botao = new Button(produto.getDescricaoPdv() + "\nR$ "
                    + FormaterCurrency.fieldFormated(produto.getValorVenda()));
            botao.setPrefSize(200, 96);
            botao.setWrapText(true);
            botao.setStyle("-fx-font-size: 18px;");
            botao.setFocusTraversable(false);
            botao.setOnAction(e -> {
                dialogo.setResult(produto);
                dialogo.close();
            });
            cartoes.getChildren().add(botao);
        }
        ScrollPane rolagem = new ScrollPane(cartoes);
        rolagem.setPannable(true);
        rolagem.setPrefViewportWidth(830);
        rolagem.setPrefViewportHeight(430);

        dialogo.getDialogPane().setContent(produtos.isEmpty()
                ? new Label("Nenhum produto sem código cadastrado. Chame o atendente.") : rolagem);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        dialogo.setResultConverter(botao -> null);
        return dialogo.showAndWait();
    }
}
