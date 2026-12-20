package br.com.cactuserp.pdv.service;

/**
 * Estado do "fechamento cego" da conferência de caixa: enquanto o operador não terminou de contar, o valor
 * esperado (e a divergência, que o revelaria por subtração) fica oculto. Ao pedir a conferência, os valores são
 * revelados e a contagem trava — não dá para "ajustar" o contado depois de ver o esperado (F3 recomeça do zero).
 * Sem estado de tela: testável sem JavaFX.
 */
public final class ConferenciaCega {

    public static final String MASCARA = "•••••";

    private final boolean ativa;
    private boolean revelada;

    public ConferenciaCega(boolean ativa) {
        this.ativa = ativa;
    }

    public boolean ativa() {
        return ativa;
    }

    /** Verdadeiro quando os valores esperado/divergência devem aparecer. */
    public boolean valoresVisiveis() {
        return !ativa || revelada;
    }

    /** O contado só pode ser editado enquanto os valores estão ocultos (ou se o modo cego está desligado). */
    public boolean contagemEditavel() {
        return !ativa || !revelada;
    }

    /** O primeiro "conferir" apenas revela; a gravação só vale depois disso. */
    public boolean podeGravar() {
        return !ativa || revelada;
    }

    public void revelar() {
        this.revelada = true;
    }

    /** Recontar: volta a ocultar (modo cego) e libera a edição. */
    public void reiniciar() {
        this.revelada = false;
    }

    /** Texto a exibir para um valor sensível (esperado/divergência). */
    public String exibir(String valorFormatado) {
        return valoresVisiveis() ? valorFormatado : MASCARA;
    }
}
