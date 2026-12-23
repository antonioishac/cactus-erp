package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.service.autorizacao.AutorizacaoGerencialService;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.List;

/**
 * Cadastro do cartão de identificação (crachá) de autorização gerencial: o titular (gerente/supervisor) escolhe o
 * próprio usuário, passa o cartão no leitor e confirma com a SENHA dele — ninguém vincula cartão em nome de outro.
 * Só o hash do código é gravado. Supervisor só enxerga o próprio usuário; gerente enxerga todos os G/S.
 */
public final class CrachaGerencialDialog {

    private CrachaGerencialDialog() {}

    public static void abrir(AutorizacaoGerencialService service, PdvOperador logado) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Cartão de autorização");
        dialog.setHeaderText("Vincular o cartão de identificação ao usuário");

        ButtonType btnVincular = new ButtonType("Vincular", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnRemover = new ButtonType("Remover cartão", ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(btnVincular, btnRemover, ButtonType.CLOSE);

        List<PdvOperador> opcoes = service.listarAutorizadores().stream()
                .filter(o -> logado.getColaborador().getNivelAutorizacao() == br.com.cactuserp.pdv.entity.NivelAutorizacao.G
                        || o.getId().equals(logado.getId()))
                .toList();
        ComboBox<PdvOperador> cbUsuario = new ComboBox<>();
        cbUsuario.setId("cbUsuarioCracha");
        cbUsuario.getItems().addAll(opcoes);
        cbUsuario.setConverter(new StringConverter<>() {
            @Override
            public String toString(PdvOperador o) {
                return o == null ? "" : o.getLogin() + " — " + o.getColaborador().getNome();
            }

            @Override
            public PdvOperador fromString(String s) {
                return null;
            }
        });
        opcoes.stream().filter(o -> o.getId().equals(logado.getId())).findFirst().ifPresent(cbUsuario.getSelectionModel()::select);
        cbUsuario.setMaxWidth(Double.MAX_VALUE);

        PasswordField pfCracha = new PasswordField();
        pfCracha.setId("pfCrachaNovo");
        pfCracha.setPromptText("Passe o cartão no leitor");
        PasswordField pfSenha = new PasswordField();
        pfSenha.setId("pfSenhaTitular");
        pfSenha.setPromptText("Senha do titular");
        pfCracha.setOnAction(e -> pfSenha.requestFocus());

        Label lblMsg = new Label();
        lblMsg.setId("lblMsgCracha");
        lblMsg.setWrapText(true);
        lblMsg.setMinHeight(20);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label("Usuário:"), 0, 0);
        grid.add(cbUsuario, 1, 0);
        grid.add(new Label("Cartão:"), 0, 1);
        grid.add(pfCracha, 1, 1);
        grid.add(new Label("Senha:"), 0, 2);
        grid.add(pfSenha, 1, 2);
        dialog.getDialogPane().setContent(new VBox(8, grid, lblMsg));
        dialog.getDialogPane().setPrefWidth(480);
        Platform.runLater(pfCracha::requestFocus);

        Button vincular = (Button) dialog.getDialogPane().lookupButton(btnVincular);
        vincular.addEventFilter(ActionEvent.ACTION, ev -> {
            ev.consume();
            executar(lblMsg, cbUsuario, () -> {
                service.vincularCracha(cbUsuario.getValue().getId(), pfCracha.getText(), pfSenha.getText());
                return "Cartão vinculado com sucesso.";
            }, pfCracha, pfSenha);
        });
        Button remover = (Button) dialog.getDialogPane().lookupButton(btnRemover);
        remover.addEventFilter(ActionEvent.ACTION, ev -> {
            ev.consume();
            executar(lblMsg, cbUsuario, () -> {
                service.removerCracha(cbUsuario.getValue().getId());
                return "Cartão removido.";
            }, pfCracha, pfSenha);
        });
        dialog.showAndWait();
    }

    private static void executar(Label lblMsg, ComboBox<PdvOperador> cb, java.util.concurrent.Callable<String> acao,
                                 PasswordField pfCracha, PasswordField pfSenha) {
        if (cb.getValue() == null) {
            lblMsg.setStyle("-fx-text-fill: #c0392b; -fx-font-weight: bold;");
            lblMsg.setText("Escolha o usuário.");
            return;
        }
        try {
            lblMsg.setStyle("-fx-text-fill: #1f7a1f; -fx-font-weight: bold;");
            lblMsg.setText(acao.call());
        } catch (Exception ex) {
            lblMsg.setStyle("-fx-text-fill: #c0392b; -fx-font-weight: bold;");
            lblMsg.setText(ex.getMessage());
        }
        pfCracha.clear();
        pfSenha.clear();
        pfCracha.requestFocus();
    }
}
