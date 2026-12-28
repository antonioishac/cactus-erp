package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.util.AutorizacaoGerencialDialog;
import br.com.cactuserp.pdv.service.LoginService;
import javafx.scene.control.TextInputDialog;
import org.springframework.beans.factory.annotation.Value;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.prefs.Preferences;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.service.ImpressaoService;
import br.com.cactuserp.pdv.service.PedidoLojaService;
import br.com.cactuserp.pdv.service.PedidoLojaService.Pedido;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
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
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.awt.Toolkit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Janela de pedidos da loja/app (F5 atualiza, Enter avança a etapa, F8 cancela com autorização de gerente, F9 imprime a comanda,
 * ESC fecha), impressão automática opcional e o aviso
 * de pedido novo, que consulta o ERP a cada 30 s. O aviso não tira o foco da tela de venda.
 */
@Component
public class PedidosLojaJanela {

    private static final Logger LOGGER = LoggerFactory.getLogger(PedidosLojaJanela.class);
    private static final Map<String, String> ROTULOS = Map.of("NOVO", "Novo", "EM_PREPARO", "Em preparo",
            "PRONTO", "Pronto", "SAIU_PARA_ENTREGA", "Saiu para entrega", "ENTREGUE", "Entregue");

    private final PedidoLojaService service;
    private final ImpressaoService impressao;
    private final SessaoPdv sessao;

    private final LoginService loginService;
    private final String impressoraCozinha;
    private final boolean imprimirAutomatico;
    /** Comandas já impressas automaticamente; persiste para não repetir ao reabrir o PDV. */
    private final Preferences preferencias = Preferences.userNodeForPackage(PedidosLojaJanela.class);

    private final Set<Long> avisados = new HashSet<>();
    private Stage stage;
    private ListView<Pedido> lista;
    private Label situacao;
    private boolean ocupado;

    public PedidosLojaJanela(PedidoLojaService service, ImpressaoService impressao, SessaoPdv sessao,
            LoginService loginService,
            @Value("${cactus.pdv.pedidos-loja.impressora-cozinha:}") String impressoraCozinha,
            @Value("${cactus.pdv.pedidos-loja.imprimir-automatico:false}") boolean imprimirAutomatico) {
        this.service = service;
        this.impressao = impressao;
        this.sessao = sessao;
        this.loginService = loginService;
        this.impressoraCozinha = impressoraCozinha;
        this.imprimirAutomatico = imprimirAutomatico;
    }

    @Scheduled(fixedDelayString = "${cactus.pdv.pedidos-loja.intervalo-ms:30000}", initialDelay = 20_000)
    public void verificarNovos() {
        if (!service.configurado() || !sessao.temOperadorLogado()) {
            return;
        }
        try {
            List<Pedido> pedidos = service.atualizar();
            Platform.runLater(() -> receber(pedidos));
            if (imprimirAutomatico) {
                imprimirNovos(pedidos);
            }
        } catch (RuntimeException ex) {
            LOGGER.debug("Pedidos da loja indisponíveis: {}", ex.getMessage());
        }
    }

    /** Thread do agendador. Só marca o que saiu; falha é tentada de novo na próxima consulta. */
    private void imprimirNovos(List<Pedido> pedidos) {
        List<String> impressas = new ArrayList<>(Arrays.asList(preferencias.get("comandas", "").split(",")));
        for (Pedido p : pedidos) {
            String id = String.valueOf(p.id());
            if ("NOVO".equals(p.status()) && !impressas.contains(id)
                    && impressao.imprimirEm(sessao.getCaixaAtual(), impressoraCozinha, PedidoLojaService.comanda(p))) {
                impressas.add(id);
                preferencias.put("comandas", String.join(",",
                        impressas.subList(Math.max(0, impressas.size() - 500), impressas.size())));
            }
        }
    }

    public void abrir(Window dono) {
        if (stage == null) {
            montar(dono);
        }
        mostrar(service.ultimos());
        stage.show();
        stage.toFront();
        lista.requestFocus();
        executar(service::atualizar);
    }

    private void montar(Window dono) {
        lista = new ListView<>();
        lista.setPlaceholder(new Label("Nenhum pedido em aberto."));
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
        Button avancar = new Button("Avançar etapa (Enter)");
        avancar.setOnAction(e -> avancar());
        Button imprimir = new Button("Imprimir comanda (F9)");
        imprimir.setOnAction(e -> imprimir());
        Button cancelar = new Button("Cancelar pedido (F8)");
        cancelar.setOnAction(e -> cancelar());
        Button atualizar = new Button("Atualizar (F5)");
        atualizar.setOnAction(e -> executar(service::atualizar));
        VBox raiz = new VBox(8, situacao, lista, new HBox(8, avancar, imprimir, cancelar, atualizar));
        raiz.setPadding(new Insets(12));
        VBox.setVgrow(lista, Priority.ALWAYS);
        Scene cena = new Scene(raiz, 720, 560);
        cena.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                avancar();
            } else if (e.getCode() == KeyCode.F8) {
                cancelar();
            } else if (e.getCode() == KeyCode.F9) {
                imprimir();
            } else if (e.getCode() == KeyCode.F5) {
                executar(service::atualizar);
            } else if (e.getCode() == KeyCode.ESCAPE) {
                stage.hide();
            } else {
                return;
            }
            e.consume();
        });
        stage = new Stage();
        stage.setTitle("Pedidos da loja");
        stage.initOwner(dono);
        stage.setScene(cena);
    }

    private void avancar() {
        Pedido p = lista.getSelectionModel().getSelectedItem();
        if (p != null) {
            executar(() -> service.avancar(p));
        }
    }

    private void cancelar() {
        Pedido p = lista.getSelectionModel().getSelectedItem();
        if (p == null || ocupado) {
            return;
        }
        TextInputDialog pergunta = new TextInputDialog();
        pergunta.initOwner(stage);
        pergunta.setTitle("Cancelar pedido");
        pergunta.setHeaderText("Cancelar o pedido " + p.id() + " de " + p.cliente()
                + "? O estoque volta e o que foi pago é reembolsado.");
        pergunta.setContentText("Motivo:");
        String motivo = pergunta.showAndWait().map(String::strip).orElse("");
        if (motivo.isEmpty()) {
            return;
        }
        AutorizacaoGerencialDialog.pedir(loginService, "Cancelar o pedido " + p.id() + " da loja")
                .ifPresent(gerente -> executar(() -> service.cancelar(p, motivo, gerente.getLogin())));
    }

    private void imprimir() {
        Pedido p = lista.getSelectionModel().getSelectedItem();
        if (p == null) {
            return;
        }
        if (!sessao.temMovimentoAtivo() && impressoraCozinha.isBlank()) {
            situacao.setText("Abra o movimento do caixa para imprimir.");
            return;
        }
        var caixa = sessao.getCaixaAtual();
        byte[] dados = PedidoLojaService.comanda(p);
        situacao.setText("Imprimindo a comanda do pedido " + p.id() + "...");
        CompletableFuture.supplyAsync(() -> impressao.imprimirEm(caixa, impressoraCozinha, dados))
                .whenComplete((ok, erro) -> Platform.runLater(() -> situacao.setText(erro == null && ok
                        ? "Comanda do pedido " + p.id() + " enviada para a impressora."
                        : "A comanda não saiu. Confira a impressora configurada.")));
    }

    private void executar(Supplier<List<Pedido>> chamada) {
        if (ocupado) {
            return;
        }
        if (!service.configurado()) {
            situacao.setText("Sincronização com o ERP não configurada neste caixa.");
            return;
        }
        ocupado = true;
        situacao.setText("Consultando o ERP...");
        CompletableFuture.supplyAsync(chamada).whenComplete((pedidos, erro) -> Platform.runLater(() -> {
            ocupado = false;
            if (erro == null) {
                receber(pedidos);
                situacao.setText(pedidos.size() + " pedido(s) em aberto.");
            } else {
                LOGGER.warn("Falha nos pedidos da loja: {}", erro.getMessage());
                situacao.setText("Sem resposta do ERP. A lista é a última lida; tente de novo (F5).");
            }
        }));
    }

    /** Thread da tela. */
    private void receber(List<Pedido> pedidos) {
        List<Long> novos = pedidos.stream().filter(p -> "NOVO".equals(p.status())).map(Pedido::id)
                .filter(avisados::add).toList();
        if (stage != null) {
            mostrar(pedidos);
        }
        if (!novos.isEmpty()) {
            avisar(novos);
        }
    }

    private void mostrar(List<Pedido> pedidos) {
        Pedido atual = lista.getSelectionModel().getSelectedItem();
        lista.setItems(FXCollections.observableArrayList(pedidos));
        int indice = 0;
        for (int i = 0; atual != null && i < pedidos.size(); i++) {
            if (pedidos.get(i).id() == atual.id()) {
                indice = i;
            }
        }
        lista.getSelectionModel().select(indice);
    }

    private void avisar(List<Long> novos) {
        Toolkit.getDefaultToolkit().beep();
        Window dono = Window.getWindows().stream().filter(w -> w instanceof Stage && w.isShowing()).findFirst()
                .orElse(null);
        if (dono == null) {
            return;
        }
        Label aviso = new Label("Novo pedido da loja: " + novos.stream().map(String::valueOf)
                .collect(Collectors.joining(", ")) + "  (Menu F12 > Pedidos da Loja)");
        aviso.setStyle("-fx-background-color:#1b5e20; -fx-text-fill:white; -fx-padding:14; -fx-font-size:15;");
        Popup popup = new Popup();
        popup.getContent().add(aviso);
        popup.show(dono, dono.getX() + 24, dono.getY() + 48);
        PauseTransition espera = new PauseTransition(Duration.seconds(10));
        espera.setOnFinished(e -> popup.hide());
        espera.play();
    }

    private static String descrever(Pedido p) {
        String itens = p.itens().stream().map(i -> "  " + PedidoLojaService.quantidade(i.quantidade()) + "x "
                + i.descricao() + (i.observacao().isBlank() ? "" : " | OBS: " + i.observacao()))
                .collect(Collectors.joining("\n"));
        return "#" + p.id() + "  " + ROTULOS.getOrDefault(p.status(), p.status()) + "  •  "
                + (p.retirada() ? "Retirada" : "Entrega") + "  •  " + p.cliente()
                + "  →  " + ROTULOS.getOrDefault(p.proximaEtapa(), p.proximaEtapa()) + "\n" + itens + "\n  "
                + PedidoLojaService.pagamento(p);
    }
}
