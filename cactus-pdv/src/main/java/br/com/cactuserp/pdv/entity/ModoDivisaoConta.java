package br.com.cactuserp.pdv.entity;

/** Como uma parte da conta foi definida. */
public enum ModoDivisaoConta {
    /** Itens marcados para o cliente; a parte vira cupom próprio. */
    I,
    /** Partes iguais (N pessoas); pagamento parcial, fecha num cupom só. */
    E,
    /** Valor livre; pagamento parcial, fecha num cupom só. */
    V
}
