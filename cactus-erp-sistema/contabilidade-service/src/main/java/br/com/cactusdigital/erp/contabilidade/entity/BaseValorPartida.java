package br.com.cactusdigital.erp.contabilidade.entity;

/**
 * Componente do valor do evento sobre o qual uma partida de regra incide. Cada base é uma
 * combinação linear de (principal, juros, multa, desconto); {@code TOTAL = principal + juros + multa - desconto}.
 * Os coeficientes permitem provar a partida dobrada da regra sem conhecer os valores do evento.
 */
public enum BaseValorPartida {
    TOTAL(1, 1, 1, -1),
    PRINCIPAL(1, 0, 0, 0),
    JUROS(0, 1, 0, 0),
    MULTA(0, 0, 1, 0),
    DESCONTO(0, 0, 0, 1);

    private final int[] coeficientes;

    BaseValorPartida(int principal, int juros, int multa, int desconto) {
        this.coeficientes = new int[] {principal, juros, multa, desconto};
    }

    /** Coeficientes na ordem (principal, juros, multa, desconto). */
    public int[] coeficientes() {
        return coeficientes.clone();
    }
}
