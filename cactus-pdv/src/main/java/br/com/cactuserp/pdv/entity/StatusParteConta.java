package br.com.cactuserp.pdv.entity;

/** Ciclo de vida de uma parte da conta dividida. */
public enum StatusParteConta {
    /** Definida, ainda sem pagamento. */
    P,
    /** Parte por itens importada para o caixa (cupom aberto). */
    A,
    /** Parte E/V já recebida (forma + valor registrados), aguardando o fechamento da conta. */
    Q,
    /** Faturada: cupom finalizado. */
    F,
    /** Estornada/removida. */
    X;

    public boolean ativa() {
        return this != X;
    }
}
