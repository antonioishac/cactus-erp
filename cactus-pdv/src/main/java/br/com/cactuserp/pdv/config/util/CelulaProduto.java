package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.dto.ProdutoVenda;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;

/** Coluna PRODUTO da venda: nome com adicionais inteiro (a linha cresce) e selo de atacado ao lado. */
public class CelulaProduto extends TableCell<ProdutoVenda, String> {

    public CelulaProduto() {
        setWrapText(true);
        setContentDisplay(ContentDisplay.RIGHT);
        setGraphicTextGap(8);
    }

    @Override
    protected void updateItem(String descricao, boolean vazio) {
        super.updateItem(descricao, vazio);
        ProdutoVenda pv = getTableRow() != null ? getTableRow().getItem() : null;
        boolean atacado = !vazio && pv != null && pv.estaEmFaixaAtacado();
        setText(vazio ? null : descricao);
        setStyle(atacado ? "-fx-font-weight: bold;" : "");
        if (atacado) {
            Label selo = new Label(pv.getRotuloFaixa());
            selo.getStyleClass().add("pdv-badge-atacado-mini");
            selo.setMinWidth(USE_PREF_SIZE);
            setGraphic(selo);
        } else {
            setGraphic(null);
        }
    }

    /** A linha pergunta a altura sem informar largura; sem a da coluna o texto não quebraria. */
    @Override
    protected double computePrefHeight(double largura) {
        return super.computePrefHeight(getTableColumn() != null ? getTableColumn().getWidth() : largura);
    }
}
