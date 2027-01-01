package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.QuiosqueModo;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.util.AutorizacaoGerencialDialog;
import br.com.cactuserp.pdv.service.LoginService;
import br.com.cactuserp.pdv.service.SupervisaoQuiosqueService;
import br.com.cactuserp.pdv.service.SupervisaoQuiosqueService.Pedido;
import java.awt.Toolkit;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Fila dos pedidos de liberação dos quiosques no terminal de atendimento (F12 &gt; Autoatendimento): Enter libera e
 * F8 nega, sempre com autorização de gerente/supervisor; ESC fecha. Pedido novo gera aviso que não tira o foco.
 */
@Component
public class SupervisaoQuiosqueJanela {

    private static final Logger LOGGER = LoggerFactory.getLogger(SupervisaoQuiosqueJanela.class);

    private final SupervisaoQuiosqueService service;
    private final SessaoPdv sessao;
    private final QuiosqueModo quiosqueModo;
    private final LoginService loginService;

    private final Set<Long> avisados = new HashSet<>();
    private Stage stage;
    private ListView<Pedido> lista;
    private Label situacao;

    public SupervisaoQuiosqueJanela(SupervisaoQuiosqueService service, SessaoPdv sessao, QuiosqueModo quiosqueModo,
                                    LoginService loginService) {
        this.service = service;
        this.sessao = sessao;
        this.quiosqueModo = quiosqueModo;
        this.loginService = loginService;
    }

    @Scheduled(fixedDelayString = "${cactus.pdv.quiosque.supervisao.intervalo-ms:3000}", initialDelay = 15_000)
    public void verificar() {
        if (quiosqueModo.ativo() || !sessao.temOperadorLogado()) {
            return;
        }
        try {
            List<Pedido> pedidos = service.pendentes();
            Platform.runLater(() -> receber(pedidos));
        } catch (RuntimeException ex) {
            LOGGER.debug("Fila do autoatendimento indisponível: {}", ex.getMessage());
        }
    }

    public void abrir(Window dono) {
        if (stage == null) {
            montar(dono);
        }
        situacao.setText("Enter libera · F8 nega · ESC fecha");
        stage.show();
        stage.toFront();
        receber(service.pendentes());
        lista.requestFocus();
    }

    private void receber(List<Pedido> pedidos) {
        boolean novo = false;
        for (Pedido p : pedidos) {
            novo |= avisados.add(p.id());
        }
        if (stage != null) {
            Pedido atual = lista.getSelectionModel().getSelectedItem();
            lista.getItems().setAll(pedidos);
            if (!pedidos.isEmpty()) {
                lista.getSelectionModel().select(Math.max(0, atual == null ? -1 : pedidos.indexOf(atual)));
            }
        }
        if (novo && (stage == null || !stage.isShowing())) {
            avisar(pedidos.size());
        }
    }

    private void avisar(int quantidade) {
        Window janela = Window.getWindows().stream().filter(Window::isFocused).findFirst().orElse(null);
        if (janela == null) {
            return;
        }
        Toolkit.getDefaultToolkit().beep();
        Label texto = new Label("Autoatendimento pedindo atendente (" + quantidade + ") · F12 > Autoatendimento");
        texto.setStyle("-fx-background-color: #1e4d2b; -fx-text-fill: white; -fx-padding: 12 18; -fx-background-radius: 8;");
        Popup popup = new Popup();
        popup.getContent().add(texto);
        popup.show(janela, janela.getX() + 24, janela.getY() + 24);
        PauseTransition espera = new PauseTransition(javafx.util.Duration.seconds(6));
        espera.setOnFinished(e -> popup.hide());
        espera.play();
    }

    private void montar(Window dono) {
        lista = new ListView<>();
        lista.setPlaceholder(new Label("Nenhum pedido aguardando."));
        lista.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(Pedido p, boolean vazio) {
                super.updateItem(p, vazio);
                setText(vazio || p == null ? null : descrever(p));
                setWrapText(true);
                setPrefWidth(0);
            }
        });
        situacao = new Label();
        Button liberar = new Button("Liberar (Enter)");
        liberar.setOnAction(e -> responder(true));
        Button negar = new Button("Negar (F8)");
        negar.setOnAction(e -> responder(false));
        VBox raiz = new VBox(8, situacao, lista, new HBox(8, liberar, negar));
        raiz.setPadding(new Insets(12));
        VBox.setVgrow(lista, Priority.ALWAYS);
        Scene cena = new Scene(raiz, 640, 420);
        cena.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                responder(true);
            } else if (e.getCode() == KeyCode.F8) {
                responder(false);
            } else if (e.getCode() == KeyCode.ESCAPE) {
                stage.hide();
            } else {
                return;
            }
            e.consume();
        });
        stage = new Stage();
        stage.setTitle("Autoatendimento");
        stage.initOwner(dono);
        stage.setScene(cena);
    }

    private static String descrever(Pedido p) {
        long segundos = Math.max(0, Duration.between(p.pedidoEm(), LocalDateTime.now()).toSeconds());
        return (p.caixa() == null ? "Quiosque" : p.caixa()) + " · há "
                + (segundos < 60 ? segundos + " s" : segundos / 60 + " min") + "\n" + p.motivo();
    }

    private void responder(boolean liberar) {
        Pedido p = lista.getSelectionModel().getSelectedItem();
        if (p == null) {
            return;
        }
        AutorizacaoGerencialDialog.pedir(loginService, (liberar ? "Liberar: " : "Negar: ") + p.motivo())
                .ifPresent(gerente -> {
                    boolean valeu = service.responder(p.id(), liberar, gerente.getLogin());
                    situacao.setText(!valeu ? "O pedido já tinha sido resolvido no quiosque."
                            : liberar ? "Liberado." : "Negado.");
                    receber(service.pendentes());
                });
    }
}
