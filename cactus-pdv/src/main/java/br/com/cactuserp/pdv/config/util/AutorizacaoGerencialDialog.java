package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.service.LoginService;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Optional;

/**
 * Diálogo ÚNICO de autorização gerencial — pedido em toda operação que exige alçada de gerente/supervisor
 * (cancelar cupom, desconto/acréscimo acima do limite, sangria, fechamento, devolução, reimpressão, desbloqueio...).
 *
 * <p>Dois modos (abas; F2/F3 alternam): <b>Usuário + senha</b> e <b>Cartão + senha</b> (o gerente passa o cartão de
 * identificação no leitor — que digita o código no campo em foco — e digita a senha). Senha e código do cartão nunca
 * aparecem na tela. Erro (credencial, nível, bloqueio por tentativas) aparece no próprio diálogo, que continua
 * aberto; ESC cancela. A regra (nível, limite de tentativas, auditoria da ação e do método) fica toda em
 * {@code AutorizacaoGerencialService}, acessado via {@link LoginService}.
 */
public final class AutorizacaoGerencialDialog {

    private static final String TITULO_PADRAO = "Autorização necessária";
    private static final String BOTAO_PADRAO = "Autorizar";

    /** Último modo usado neste terminal: quem usa cartão não precisa trocar de aba toda vez. */
    private static volatile boolean ultimoFoiCracha;

    private AutorizacaoGerencialDialog() {}

    /** Diálogo com título/botão padrão — cobre a maioria dos casos. */
    public static Optional<PdvOperador> pedir(LoginService loginService, String contextoMensagem) {
        return pedir(loginService, TITULO_PADRAO, contextoMensagem, BOTAO_PADRAO, Alert.AlertType.ERROR);
    }

    /** {@code aoCriar} recebe o diálogo antes de abrir (ex.: fechá-lo quando a liberação chega de outro terminal). */
    public static Optional<PdvOperador> pedir(LoginService loginService, String contextoMensagem,
                                              java.util.function.Consumer<Dialog<PdvOperador>> aoCriar) {
        return pedir(loginService, TITULO_PADRAO, contextoMensagem, BOTAO_PADRAO, Alert.AlertType.ERROR, aoCriar);
    }

    /** Variante customizável (título/texto do botão); o tipo de alerta é mantido por compatibilidade. */
    public static Optional<PdvOperador> pedir(LoginService loginService, String tituloDialogo,
                                               String contextoMensagem, String textoBotaoConfirmar,
                                               Alert.AlertType tipoAlertaErro) {
        return pedir(loginService, tituloDialogo, contextoMensagem, textoBotaoConfirmar, tipoAlertaErro, d -> { });
    }

    private static Optional<PdvOperador> pedir(LoginService loginService, String tituloDialogo, String contextoMensagem,
            String textoBotaoConfirmar, Alert.AlertType tipoAlertaErro,
            java.util.function.Consumer<Dialog<PdvOperador>> aoCriar) {
        Dialog<PdvOperador> dialog = new Dialog<>();
        dialog.setTitle(tituloDialogo);
        dialog.setHeaderText(contextoMensagem);

        ButtonType btnAutorizar = new ButtonType(textoBotaoConfirmar, ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnAutorizar, ButtonType.CANCEL);

        TextField tfLogin = new TextField();
        tfLogin.setId("tfLoginGerente");
        tfLogin.setPromptText("Login do gerente/supervisor");
        PasswordField pfSenhaLogin = new PasswordField();
        pfSenhaLogin.setId("pfSenhaLogin");
        pfSenhaLogin.setPromptText("Senha");
        PasswordField pfCracha = new PasswordField();
        pfCracha.setId("pfCracha");
        pfCracha.setPromptText("Passe o cartão no leitor");
        PasswordField pfSenhaCracha = new PasswordField();
        pfSenhaCracha.setId("pfSenhaCracha");
        pfSenhaCracha.setPromptText("Senha");

        // Os dois modos ficam SEMPRE na cena (StackPane, só um visível): o PopupPadrao decide se há campo de texto
        // olhando a cena na abertura e, com campo, desliga as letras-atalho (C = Cancelar). Num TabPane a aba
        // inativa nem existe ainda e a leitura do cartão ("CARD...") acionaria o Cancelar.
        GridPane gradeLogin = grade("Login:", tfLogin, "Senha:", pfSenhaLogin);
        GridPane gradeCracha = grade("Cartão:", pfCracha, "Senha:", pfSenhaCracha);
        StackPane modos = new StackPane(gradeLogin, gradeCracha);
        ToggleButton abaLogin = new ToggleButton("Usuário + senha (F2)");
        ToggleButton abaCracha = new ToggleButton("Cartão + senha (F3)");
        abaLogin.setId("abaLogin");
        abaCracha.setId("abaCracha");
        ToggleGroup grupo = new ToggleGroup();
        abaLogin.setToggleGroup(grupo);
        abaCracha.setToggleGroup(grupo);
        abaLogin.setFocusTraversable(false);
        abaCracha.setFocusTraversable(false);
        abaLogin.setMaxWidth(Double.MAX_VALUE);
        abaCracha.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(abaLogin, Priority.ALWAYS);
        HBox.setHgrow(abaCracha, Priority.ALWAYS);
        HBox seletor = new HBox(8, abaLogin, abaCracha);
        // Sempre uma opção marcada (clicar na já marcada não desmarca).
        grupo.selectedToggleProperty().addListener((o, antigo, novo) -> {
            if (novo == null) {
                grupo.selectToggle(antigo);
            }
        });
        Runnable mostrarModo = () -> {
            boolean cracha = abaCracha.isSelected();
            gradeCracha.setVisible(cracha);
            gradeCracha.setManaged(cracha);
            gradeLogin.setVisible(!cracha);
            gradeLogin.setManaged(!cracha);
        };

        Label lblErro = new Label();
        lblErro.setId("lblErroAutorizacao");
        lblErro.setWrapText(true);
        lblErro.setStyle("-fx-text-fill: #c0392b; -fx-font-weight: bold;");
        lblErro.setMinHeight(20);

        dialog.getDialogPane().setContent(new VBox(8, seletor, modos, lblErro));
        dialog.getDialogPane().setPrefWidth(480);
        dialog.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);

        Runnable focar = () -> Platform.runLater(() -> (abaCracha.isSelected() ? pfCracha : tfLogin).requestFocus());
        grupo.selectedToggleProperty().addListener((o, a, n) -> {
            mostrarModo.run();
            lblErro.setText("");
            focar.run();
        });
        (ultimoFoiCracha ? abaCracha : abaLogin).setSelected(true);
        mostrarModo.run();
        focar.run();
        // PopupPadrao pode focar o botão padrão logo após abrir; refocamos o campo depois dele, com uma pequena folga.
        dialog.setOnShown(e -> {
            Platform.runLater(focar);
            javafx.animation.PauseTransition folga = new javafx.animation.PauseTransition(javafx.util.Duration.millis(250));
            folga.setOnFinished(ev -> {
                if (dialog.getDialogPane().getScene() != null
                        && dialog.getDialogPane().getScene().getFocusOwner() instanceof Button) {
                    focar.run(); // só se o foco foi roubado pelo botão: não atrapalha quem já está digitando
                }
            });
            folga.play();
        });

        // Leitor de cartão termina com ENTER: vai para a senha em vez de acionar o botão.
        pfCracha.setOnAction(e -> pfSenhaCracha.requestFocus());
        tfLogin.setOnAction(e -> pfSenhaLogin.requestFocus());

        dialog.getDialogPane().addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.F2) {
                abaLogin.setSelected(true);
                ev.consume();
            } else if (ev.getCode() == KeyCode.F3) {
                abaCracha.setSelected(true);
                ev.consume();
            }
        });

        PdvOperador[] autorizado = new PdvOperador[1];
        Button ok = (Button) dialog.getDialogPane().lookupButton(btnAutorizar);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            boolean cracha = abaCracha.isSelected();
            try {
                autorizado[0] = cracha
                        ? loginService.autorizarGerentePorCracha(pfCracha.getText(), pfSenhaCracha.getText(), contextoMensagem)
                        : loginService.autorizarGerentePorLogin(tfLogin.getText(), pfSenhaLogin.getText(), contextoMensagem);
                ultimoFoiCracha = cracha;
            } catch (Exception ex) {
                ev.consume(); // mantém o diálogo aberto para nova tentativa
                lblErro.setText(ex.getMessage());
                pfSenhaLogin.clear();
                pfSenhaCracha.clear();
                if (cracha) {
                    pfCracha.clear();
                    pfCracha.requestFocus();
                } else {
                    pfSenhaLogin.requestFocus();
                }
            }
        });

        dialog.setResultConverter(button -> button == btnAutorizar ? autorizado[0] : null);
        aoCriar.accept(dialog);
        return dialog.showAndWait();
    }

    private static GridPane grade(String rotulo1, Node campo1, String rotulo2, Node campo2) {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setStyle("-fx-padding: 14 4 4 4;");
        grid.add(new Label(rotulo1), 0, 0);
        grid.add(campo1, 1, 0);
        grid.add(new Label(rotulo2), 0, 1);
        grid.add(campo2, 1, 1);
        return grid;
    }
}
