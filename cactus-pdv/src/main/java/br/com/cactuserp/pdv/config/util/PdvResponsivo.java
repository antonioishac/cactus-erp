package br.com.cactuserp.pdv.config.util;

import javafx.scene.layout.Region;

/**
 * Faixas de tamanho da tela principal do PDV: o CSS não consegue reagir à largura da janela,
 * então este helper troca uma classe de estilo na raiz ({@code pdv-compacto}, {@code pdv-amplo})
 * e o CSS escala fontes/alturas a partir dela. Não toca em atalhos nem em foco.
 */
public final class PdvResponsivo {

    public static final String COMPACTO = "pdv-compacto";
    public static final String AMPLO = "pdv-amplo";
    static final double LIMITE_COMPACTO = 1240;
    static final double LIMITE_AMPLO = 1700;

    private PdvResponsivo() {
    }

    /** Aplica a faixa atual e a mantém atualizada quando a janela for redimensionada. */
    public static void instalar(Region raiz) {
        raiz.widthProperty().addListener((obs, antes, agora) -> aplicar(raiz, agora.doubleValue()));
        aplicar(raiz, raiz.getWidth() > 0 ? raiz.getWidth() : raiz.getPrefWidth());
    }

    static void aplicar(Region raiz, double largura) {
        raiz.getStyleClass().removeAll(COMPACTO, AMPLO);
        if (largura <= 0) return;
        if (largura < LIMITE_COMPACTO) {
            raiz.getStyleClass().add(COMPACTO);
        } else if (largura >= LIMITE_AMPLO) {
            raiz.getStyleClass().add(AMPLO);
        }
    }
}
