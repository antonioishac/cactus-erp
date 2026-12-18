package br.com.cactuserp.pdv.config.util;

import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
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
 * <p><b>Visual</b>: moldura única (cabeçalho com o título, rodapé com as teclas disponíveis) e tema
 * de {@code Alert}/{@code Dialog} em {@code popup-padrao.css}. O conteúdo de cada tela não é alterado.
 */
public final class PopupPadrao {

    private static final Logger LOGGER = LoggerFactory.getLogger(PopupPadrao.class);
    private static final String CSS = "/fxml/styles/popup-padrao.css";
    private static final String MARCA = "padronizada";
    private static final Pattern TECLA_NO_ROTULO = Pattern.compile("(?i)\\b(F(?:1[0-2]|[1-9])|ESC)\\b");
    private static final double ALTURA_CABECALHO = 46;
    private static final double ALTURA_RODAPE = 38;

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
                            padronizar(janela);
                        } catch (RuntimeException e) {
                            LOGGER.warn("Não foi possível padronizar a janela '{}': {}", janela, e.toString());
                        }
                    }
                }
            }
        });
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
        Parent original = scene.getRoot();
        boolean travada = stage.getOnCloseRequest() != null;

        // Os rótulos ficam prontos antes de a moldura mexer na árvore.
        Map<KeyCode, String> atalhos = atalhosDosBotoes(original);
        boolean temPadrao = temBotaoPadrao(original);

        if (stage.getStyle() != StageStyle.TRANSPARENT && !original.getStyleClass().contains("sem-moldura")) {
            envolver(stage, scene, original, atalhos, temPadrao, travada);
        }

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

    private static void envolver(Stage stage, Scene scene, Parent original, Map<KeyCode, String> atalhos,
                                 boolean temPadrao, boolean travada) {
        double largura = scene.getWidth();
        double altura = scene.getHeight();

        Label marca = new Label("CACTUS PDV");
        marca.getStyleClass().add("popup-marca");
        Label titulo = new Label(stage.getTitle() == null ? "" : stage.getTitle());
        titulo.getStyleClass().add("popup-titulo");
        stage.titleProperty().addListener((o, antigo, novo) -> titulo.setText(novo == null ? "" : novo));
        Region espaco = new Region();
        HBox.setHgrow(espaco, Priority.ALWAYS);
        HBox cabecalho = new HBox(12, marca, titulo, espaco);
        cabecalho.setAlignment(Pos.CENTER_LEFT);
        cabecalho.getStyleClass().add("popup-cabecalho");
        cabecalho.setMinHeight(ALTURA_CABECALHO);
        cabecalho.setPrefHeight(ALTURA_CABECALHO);

        HBox rodape = new HBox(16);
        rodape.setAlignment(Pos.CENTER_LEFT);
        rodape.getStyleClass().add("popup-rodape");
        rodape.setMinHeight(ALTURA_RODAPE);
        rodape.setPrefHeight(ALTURA_RODAPE);
        Map<String, String> dicas = new LinkedHashMap<>();
        atalhos.forEach((tecla, rotulo) -> dicas.put(tecla.getName(), rotulo));
        if (temPadrao) {
            dicas.putIfAbsent("Enter", "Confirmar");
        }
        if (!travada) {
            dicas.putIfAbsent("Esc", "Fechar");
        }
        dicas.putIfAbsent("Tab", "Próximo campo");
        dicas.forEach((tecla, rotulo) -> rodape.getChildren().add(dica(tecla, rotulo)));

        scene.setRoot(new Region()); // solta o conteúdo da cena para poder reparentá-lo
        BorderPane moldura = new BorderPane(original);
        moldura.setTop(cabecalho);
        moldura.setBottom(rodape);
        moldura.getStyleClass().add("popup-moldura");
        moldura.setPrefSize(largura, altura + ALTURA_CABECALHO + ALTURA_RODAPE);
        scene.setRoot(moldura);
        stage.sizeToScene();
    }

    private static Node dica(String tecla, String rotulo) {
        Label chave = new Label(tecla.toUpperCase());
        chave.getStyleClass().add("popup-tecla");
        Label texto = new Label(rotulo);
        texto.getStyleClass().add("popup-tecla-texto");
        HBox caixa = new HBox(6, chave, texto);
        caixa.setAlignment(Pos.CENTER_LEFT);
        return caixa;
    }

    private static Map<KeyCode, String> atalhosDosBotoes(Parent raiz) {
        Map<KeyCode, String> mapa = new LinkedHashMap<>();
        for (Node no : raiz.lookupAll(".button")) {
            if (no instanceof Button botao && botao.getText() != null) {
                Matcher m = TECLA_NO_ROTULO.matcher(botao.getText());
                if (m.find()) {
                    KeyCode tecla = m.group(1).equalsIgnoreCase("ESC") ? KeyCode.ESCAPE : KeyCode.valueOf(m.group(1).toUpperCase());
                    mapa.putIfAbsent(tecla, rotuloLimpo(botao.getText(), m.group()));
                }
            }
        }
        return mapa;
    }

    private static String rotuloLimpo(String texto, String tecla) {
        String limpo = texto.replace(tecla, "").replaceAll("[\\[\\]()\\-\\n]+", " ").trim().replaceAll("\\s+", " ");
        if (limpo.isEmpty()) {
            return tecla;
        }
        String minusculo = limpo.toLowerCase();
        return Character.toUpperCase(minusculo.charAt(0)) + minusculo.substring(1);
    }

    private static boolean temBotaoPadrao(Parent raiz) {
        for (Node no : raiz.lookupAll(".button")) {
            if (no instanceof Button botao && botao.isDefaultButton()) {
                return true;
            }
        }
        return false;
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

    private static boolean temCampoDeTexto(Parent raiz) {
        for (Node no : raiz.lookupAll("*")) {
            if (no instanceof TextInputControl || no instanceof ComboBoxBase<?>) {
                return true;
            }
        }
        return false;
    }
}
