package br.com.cactuserp.pdv.config.util;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Padrão único das janelas flutuantes (modais) do PDV, aplicado num só ponto — qualquer janela
 * modal que abra, inclusive {@code Alert}/{@code Dialog}, passa por aqui sem precisar de código
 * em cada tela. {@link #instalar()} é chamado uma vez na subida da aplicação.
 *
 * <p><b>Teclado</b> (o PDV não pode depender de mouse):
 * <ul>
 *   <li>botão rotulado com {@code F1..F12} ou {@code ESC} (ex.: {@code "CONFIRMAR (F2)"}) é acionado
 *       pela tecla, em qualquer ponto da janela, mesmo com o foco num campo de texto;</li>
 *   <li>{@code ESC} fecha a janela (respeitando as travadas, que consomem o pedido de fechamento) e
 *       {@code ENTER} aciona o botão com foco ou o botão padrão;</li>
 *   <li>o foco inicial vai para o primeiro campo editável (ou o botão padrão);</li>
 *   <li>em {@code Alert}/{@code Dialog} as opções ganham a letra de atalho ({@code S}im, {@code N}ão…),
 *       exceto quando há campo de texto, onde a letra é digitada.</li>
 * </ul>
 *
 * <p><b>Visual</b>: cada tela segue a identidade da tela de venda e da de pagamento (cabeçalho azul,
 * fundo cinza, cartões brancos, botões de tecla) no seu próprio FXML/CSS; aqui só o tema de
 * {@code Alert}/{@code Dialog} em {@code popup-padrao.css}.
 */
public final class PopupPadrao {

    private static final Logger LOGGER = LoggerFactory.getLogger(PopupPadrao.class);
    private static final String CSS = "/fxml/styles/popup-padrao.css";
    private static final String MARCA = "padronizada";
    private static final Pattern TECLA_NO_ROTULO = Pattern.compile("(?i)\\b(F(?:1[0-2]|[1-9])|ESC)\\b");

    private static boolean instalado;

    private PopupPadrao() {
    }

    /** Registra o padrão para toda janela que abrir daqui em diante. Idempotente. */
    public static synchronized void instalar() {
        if (instalado) {
            return;
        }
        instalado = true;
        Window.getWindows().addListener((ListChangeListener<Window>) mudanca -> {
            while (mudanca.next()) {
                if (mudanca.wasAdded()) {
                    for (Window janela : mudanca.getAddedSubList()) {
                        try {
                            aplicarControles(janela);
                            padronizar(janela);
                        } catch (RuntimeException e) {
                            LOGGER.warn("Não foi possível padronizar a janela '{}': {}", janela, e.toString());
                        }
                    }
                }
            }
        });
    }

    /** Tema base dos controles em toda janela (inclusive a principal), mesmo quando a Scene for trocada depois. */
    private static void aplicarControles(Window janela) {
        if (!(janela instanceof Stage stage)) {
            return;
        }
        var url = PopupPadrao.class.getResource("/fxml/styles/pdv-controles.css");
        if (url == null) {
            return;
        }
        String css = url.toExternalForm();
        java.util.function.Consumer<Scene> aplicar = sc -> {
            if (sc != null && !sc.getStylesheets().contains(css)) {
                sc.getStylesheets().add(0, css);
            }
        };
        aplicar.accept(stage.getScene());
        stage.sceneProperty().addListener((obs, antiga, nova) -> aplicar.accept(nova));
    }

    private static void padronizar(Window janela) {
        if (!(janela instanceof Stage stage) || stage.getModality() == Modality.NONE || stage.getScene() == null) {
            return;
        }
        Scene scene = stage.getScene();
        if (scene.getProperties().putIfAbsent(MARCA, Boolean.TRUE) != null) {
            return;
        }
        String css = PopupPadrao.class.getResource(CSS) != null ? PopupPadrao.class.getResource(CSS).toExternalForm() : null;
        if (css != null && !scene.getStylesheets().contains(css)) {
            scene.getStylesheets().add(css);
        }
        if (scene.getRoot() instanceof DialogPane painel) {
            padronizarAlerta(stage, scene, painel);
        } else {
            padronizarJanela(stage, scene);
        }
    }

    // ------------------------------------------------------------------ janelas das telas

    private static void padronizarJanela(Stage stage, Scene scene) {

        // Teclas de função/ESC dos botões: filtro (antes dos campos) para valer com o foco em qualquer controle.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            KeyCode tecla = evento.getCode();
            if (tecla != KeyCode.ESCAPE && !(tecla.isFunctionKey())) {
                return;
            }
            if (evento.isAltDown() || evento.isControlDown() || evento.isShiftDown() || evento.isMetaDown()) {
                return;
            }
            if (tecla == KeyCode.ESCAPE && scene.getFocusOwner() instanceof ComboBoxBase<?> combo && combo.isShowing()) {
                return;
            }
            Button botao = botaoDaTecla(scene.getRoot(), tecla);
            if (botao != null) {
                evento.consume();
                botao.fire();
            }
        });

        // ESC sem botão próprio: fecha pelo pedido de fechamento (janela travada consome e continua aberta).
        // ENTER com um botão em foco aciona esse botão (o botão padrão o próprio JavaFX já trata).
        scene.addEventHandler(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.isConsumed()) {
                return;
            }
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            } else if (evento.getCode() == KeyCode.ENTER && scene.getFocusOwner() instanceof Button focado && !focado.isDisabled()) {
                evento.consume();
                focado.fire();
            }
        });

        stage.addEventHandler(WindowEvent.WINDOW_SHOWN, evento -> focoInicial(scene));
    }

    private static Button botaoDaTecla(Parent raiz, KeyCode tecla) {
        for (Node no : raiz.lookupAll(".button")) {
            if (no instanceof Button botao && botao.getText() != null && botao.isVisible() && !botao.isDisabled() && botao.getScene() != null) {
                Matcher m = TECLA_NO_ROTULO.matcher(botao.getText());
                while (m.find()) {
                    KeyCode doRotulo = m.group(1).equalsIgnoreCase("ESC") ? KeyCode.ESCAPE : KeyCode.valueOf(m.group(1).toUpperCase());
                    if (doRotulo == tecla) {
                        return botao;
                    }
                }
            }
        }
        return null;
    }

    private static void focoInicial(Scene scene) {
        javafx.application.Platform.runLater(() -> {
            Node atual = scene.getFocusOwner();
            if (atual instanceof TextInputControl || atual instanceof ComboBoxBase<?>) {
                return;
            }
            Node alvo = primeiroEditavel(scene.getRoot());
            if (alvo == null) {
                alvo = botaoPadrao(scene.getRoot());
            }
            if (alvo != null) {
                alvo.requestFocus();
            }
        });
    }

    private static Node primeiroEditavel(Parent raiz) {
        for (Node no : raiz.lookupAll("*")) {
            if (no instanceof TextInputControl campo && campo.isVisible() && !campo.isDisabled() && campo.isEditable() && campo.isFocusTraversable()) {
                return campo;
            }
        }
        return null;
    }

    private static Node botaoPadrao(Parent raiz) {
        for (Node no : raiz.lookupAll(".button")) {
            if (no instanceof Button botao && botao.isDefaultButton() && botao.isVisible() && !botao.isDisabled()) {
                return botao;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Alert / Dialog

    private static void padronizarAlerta(Stage stage, Scene scene, DialogPane painel) {
        painel.getStyleClass().add("alerta-padrao");
        boolean temCampo = temCampoDeTexto(painel);
        Set<ButtonType> tipos = Set.copyOf(painel.getButtonTypes());
        List<Button> botoes = new ArrayList<>();
        for (ButtonType tipo : tipos) {
            Node no = painel.lookupButton(tipo);
            if (no instanceof Button botao) {
                botoes.add(botao);
            }
        }
        if (!temCampo) {
            Map<KeyCode, Button> usados = new LinkedHashMap<>();
            for (Button botao : botoes) {
                String texto = botao.getText() == null ? "" : botao.getText().replace("_", "").trim();
                KeyCode tecla = texto.isEmpty() ? null : KeyCode.getKeyCode(texto.substring(0, 1).toUpperCase());
                if (tecla != null && tecla.isLetterKey() && !usados.containsKey(tecla)) {
                    usados.put(tecla, botao);
                    if (!texto.matches(".*\\([A-Za-z]\\)$")) {
                        botao.setText(texto + " (" + tecla.getName() + ")");
                    }
                }
            }
            scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
                Button botao = usados.get(evento.getCode());
                if (botao != null && !evento.isControlDown() && !evento.isAltDown() && !evento.isMetaDown() && !botao.isDisabled()) {
                    evento.consume();
                    botao.fire();
                }
            });
        }
        scene.addEventHandler(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.isConsumed()) {
                return;
            }
            if (evento.getCode() == KeyCode.ENTER && scene.getFocusOwner() instanceof Button focado && !focado.isDisabled()) {
                evento.consume();
                focado.fire();
            }
        });
        stage.addEventHandler(WindowEvent.WINDOW_SHOWN, evento -> javafx.application.Platform.runLater(() -> {
            ajustarAlturaDaMensagem(stage, painel);
            if (temCampo) {
                Node campo = primeiroEditavel(painel);
                if (campo != null) {
                    campo.requestFocus();
                    return;
                }
            }
            for (Button botao : botoes) {
                if (botao.isDefaultButton()) {
                    botao.requestFocus();
                    return;
                }
            }
        }));
    }

    /**
     * O JavaFX calcula a altura do Alert com a mensagem numa linha só; com quebra de linha o texto era cortado
     * ("... nada foi"). Reservamos a altura real do texto na largura final e reajustamos a janela.
     */
    private static void ajustarAlturaDaMensagem(Stage stage, DialogPane painel) {
        painel.applyCss();
        painel.layout();
        if (painel.lookup(".content.label") instanceof javafx.scene.control.Label msg && msg.isWrapText() && msg.getWidth() > 0) {
            double alvo = msg.prefHeight(msg.getWidth());
            if (alvo > msg.getHeight()) {
                msg.setMinHeight(alvo);
                msg.setPrefHeight(alvo);
                stage.sizeToScene();
            }
        }
    }

    private static boolean temCampoDeTexto(Parent raiz) {
        for (Node no : raiz.lookupAll("*")) {
            if (no instanceof TextInputControl || no instanceof ComboBoxBase<?>) {
                return true;
            }
        }
        return false;
    }
}
