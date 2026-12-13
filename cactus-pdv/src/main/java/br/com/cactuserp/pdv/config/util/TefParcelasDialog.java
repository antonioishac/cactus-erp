package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.tef.TefParcelamentoPolicy;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Escolha do número de parcelas do crédito TEF. As opções vêm de {@link TefParcelamentoPolicy#opcoes} (máximo e
 * valor mínimo por parcela configuráveis); a mesma política valida de novo no {@code VendaTefOrquestrador}.
 */
public final class TefParcelasDialog {

    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));

    private TefParcelasDialog() {}

    /** @return parcelas escolhidas; vazio se o operador cancelou. Com uma única opção (1x) não abre diálogo. */
    public static Optional<Integer> escolher(Window dono, TefParcelamentoPolicy policy, BigDecimal valor) {
        List<Integer> opcoes = policy.opcoes(valor);
        if (opcoes.size() == 1) {
            return Optional.of(1);
        }
        Dialog<Integer> dialog = new Dialog<>();
        if (dono != null) {
            dialog.initOwner(dono);
        }
        dialog.setTitle("Parcelas do crédito");
        dialog.setHeaderText("Valor no cartão: " + MOEDA.format(valor) + "\nParcela mínima: "
                + MOEDA.format(policy.valorMinimoParcela()));

        ButtonType ok = new ButtonType("Confirmar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);

        ListView<Integer> lista = new ListView<>();
        lista.getItems().addAll(opcoes);
        lista.setPrefHeight(Math.min(320, 36 + 28 * opcoes.size()));
        lista.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Integer n, boolean empty) {
                super.updateItem(n, empty);
                setText(empty || n == null ? null
                        : n == 1 ? "À vista - " + MOEDA.format(valor)
                        : n + "x de " + MOEDA.format(TefParcelamentoPolicy.valorParcela(valor, n)));
            }
        });
        lista.getSelectionModel().selectFirst();
        // ENTER confirma / duplo clique confirma.
        lista.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && lista.getSelectionModel().getSelectedItem() != null) {
                dialog.setResult(lista.getSelectionModel().getSelectedItem());
                dialog.close();
            }
        });
        dialog.getDialogPane().setContent(lista);
        dialog.setResultConverter(b -> b == ok ? lista.getSelectionModel().getSelectedItem() : null);
        Platform.runLater(lista::requestFocus);
        return dialog.showAndWait();
    }
}
