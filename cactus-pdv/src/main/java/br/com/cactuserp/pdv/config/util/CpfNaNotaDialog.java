package br.com.cactuserp.pdv.config.util;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Optional;

/** Teclado numérico na tela para o cliente digitar o CPF. Vazio confirmado = tirar o CPF da nota. */
public final class CpfNaNotaDialog {

    private CpfNaNotaDialog() {
    }

    public static Optional<String> pedir(Window dono, String atual) {
        Dialog<String> dialogo = new Dialog<>();
        dialogo.initOwner(dono);
        dialogo.setTitle("CPF na nota");
        dialogo.setHeaderText("Digite o seu CPF");

        TextField campo = new TextField(atual == null ? "" : atual);
        campo.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("\\d{0,11}") ? c : null));
        campo.setStyle("-fx-font-size: 28px;");
        Label erro = new Label();
        erro.setStyle("-fx-text-fill: #c62828;");

        GridPane teclado = new GridPane();
        teclado.setHgap(8);
        teclado.setVgap(8);
        String[] teclas = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "Limpar", "0", "Apagar"};
        for (int i = 0; i < teclas.length; i++) {
            String tecla = teclas[i];
            Button botao = new Button(tecla);
            botao.setPrefSize(110, 64);
            botao.setFocusTraversable(false);
            botao.setOnAction(e -> {
                switch (tecla) {
                    case "Limpar" -> campo.clear();
                    case "Apagar" -> campo.setText(campo.getText().substring(0, Math.max(0, campo.getLength() - 1)));
                    default -> campo.appendText(tecla);
                }
                erro.setText("");
            });
            teclado.add(botao, i % 3, i / 3);
        }

        ButtonType confirmar = new ButtonType("Confirmar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(confirmar, ButtonType.CANCEL);
        dialogo.getDialogPane().setContent(new VBox(12, campo, erro, teclado));
        dialogo.getDialogPane().lookupButton(confirmar).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (!campo.getText().isEmpty() && !Cpf.valido(campo.getText())) {
                erro.setText("CPF inválido. Confira os números.");
                e.consume();
            }
        });
        dialogo.setResultConverter(botao -> botao == confirmar ? campo.getText() : null);
        return dialogo.showAndWait();
    }
}
