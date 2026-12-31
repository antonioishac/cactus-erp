package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.OpcaoProdutoService;
import br.com.cactuserp.pdv.service.OpcaoProdutoService.Grupo;
import br.com.cactuserp.pdv.service.OpcaoProdutoService.Opcao;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Adicionais/opções por toque (autoatendimento): botões grandes, respeitando mínimo e máximo de cada grupo. */
public final class OpcoesToqueDialog {

    private OpcoesToqueDialog() {
    }

    /** Vazio = o cliente desistiu do item. */
    public static Optional<OpcaoProdutoService.Selecao> pedir(Window dono, String produto, List<Grupo> grupos) {
        Dialog<OpcaoProdutoService.Selecao> dialogo = criar(produto, grupos);
        dialogo.initOwner(dono);
        return dialogo.showAndWait();
    }

    static Dialog<OpcaoProdutoService.Selecao> criar(String produto, List<Grupo> grupos) {
        Dialog<OpcaoProdutoService.Selecao> dialogo = new Dialog<>();
        dialogo.setTitle("Adicionais");
        dialogo.setHeaderText(produto);
        ButtonType confirmar = new ButtonType("Adicionar", ButtonData.OK_DONE);
        ButtonType cancelar = new ButtonType("Cancelar", ButtonData.CANCEL_CLOSE);
        dialogo.getDialogPane().getButtonTypes().addAll(cancelar, confirmar);
        Button botaoConfirmar = (Button) dialogo.getDialogPane().lookupButton(confirmar);

        // uma lista de botões por grupo, na mesma ordem dos grupos
        List<List<ToggleButton>> botoes = new ArrayList<>();
        Runnable conferir = () -> {
            boolean faltando = false;
            for (int i = 0; i < botoes.size(); i++) {
                faltando |= botoes.get(i).stream().filter(ToggleButton::isSelected).count() < grupos.get(i).min();
            }
            botaoConfirmar.setDisable(faltando);
        };

        VBox conteudo = new VBox(16);
        for (Grupo grupo : grupos) {
            Label titulo = new Label(grupo.nome() + " — " + regra(grupo));
            titulo.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
            TilePane opcoes = new TilePane(10, 10);
            opcoes.setPrefColumns(3);
            List<ToggleButton> doGrupo = new ArrayList<>();
            botoes.add(doGrupo);
            for (Opcao opcao : grupo.opcoes()) {
                ToggleButton botao = new ToggleButton(opcao.nome() + (opcao.preco().signum() > 0
                        ? "\n+ R$ " + FormaterCurrency.fieldFormated(opcao.preco()) : ""));
                botao.setPrefSize(220, 115); // cabe nome em 2 linhas + preço
                botao.setWrapText(true);
                botao.setFocusTraversable(false);
                estilizar(botao);
                botao.selectedProperty().addListener((o, antes, agora) -> estilizar(botao));
                botao.setOnAction(e -> {
                    if (botao.isSelected()) {
                        List<ToggleButton> outros = doGrupo.stream()
                                .filter(b -> b != botao && b.isSelected()).toList();
                        if (grupo.max() == 1) {
                            // escolha única: o toque troca a opção
                            outros.forEach(b -> b.setSelected(false));
                        } else if (outros.size() >= grupo.max()) {
                            botao.setSelected(false);
                        }
                    }
                    conferir.run();
                });
                doGrupo.add(botao);
                opcoes.getChildren().add(botao);
            }
            conteudo.getChildren().add(new VBox(8, titulo, opcoes));
        }
        conferir.run();

        ScrollPane rolagem = new ScrollPane(conteudo);
        rolagem.setPannable(true);
        rolagem.setFitToWidth(true);
        rolagem.setPrefViewportWidth(700);
        rolagem.setPrefViewportHeight(430);
        dialogo.getDialogPane().setContent(rolagem);
        for (ButtonType tipo : List.of(cancelar, confirmar)) {
            Button botao = (Button) dialogo.getDialogPane().lookupButton(tipo);
            botao.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-padding: 16 36;");
            // sem isto a barra de botões fixa a largura padrão e o rótulo grande vira "Adicio..."
            ButtonBar.setButtonUniformSize(botao, false);
            botao.setMinWidth(Region.USE_PREF_SIZE);
        }

        dialogo.setResultConverter(tipo -> {
            if (tipo != confirmar) {
                return null;
            }
            List<List<Opcao>> escolhas = new ArrayList<>();
            for (int g = 0; g < grupos.size(); g++) {
                List<Opcao> escolhidas = new ArrayList<>();
                for (int i = 0; i < botoes.get(g).size(); i++) {
                    if (botoes.get(g).get(i).isSelected()) {
                        escolhidas.add(grupos.get(g).opcoes().get(i));
                    }
                }
                escolhas.add(escolhidas);
            }
            return OpcaoProdutoService.montar(grupos, escolhas);
        });
        return dialogo;
    }

    private static void estilizar(ToggleButton botao) {
        botao.setStyle("-fx-font-size: 19px; -fx-text-alignment: center; -fx-background-radius: 8; "
                + (botao.isSelected()
                ? "-fx-background-color: #2969c9; -fx-text-fill: white; -fx-font-weight: bold;"
                : "-fx-background-color: #f4f6f9; -fx-border-color: #9aa0a6; -fx-border-radius: 8;"));
    }

    private static String regra(Grupo grupo) {
        String quantas = grupo.min() == grupo.max() ? "escolha " + grupo.min()
                : grupo.min() == 0 ? "até " + grupo.max() + " (opcional)"
                : "de " + grupo.min() + " a " + grupo.max();
        return grupo.cobraSoOMaior() ? quantas + ", cobra o mais caro" : quantas;
    }
}
