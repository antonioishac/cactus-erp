package br.com.cactuserp.pdv.entity;

/** Modalidade da transação TEF ({@code PDV_TEF_TRANSACAO.TIPO}). */
public enum TipoTransacaoTef {
    CREDITO("C", "03"), DEBITO("D", "04"), PIX("X", "17");

    private final String codigo;
    /** Código de meio de pagamento da NFC-e ({@code tPag}) correspondente. */
    private final String tPag;

    TipoTransacaoTef(String codigo, String tPag) {
        this.codigo = codigo;
        this.tPag = tPag;
    }

    public String codigo() {
        return codigo;
    }

    public String tPag() {
        return tPag;
    }

    public static TipoTransacaoTef deCodigo(String codigo) {
        for (TipoTransacaoTef t : values()) {
            if (t.codigo.equals(codigo)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Tipo TEF desconhecido: " + codigo);
    }

    /** Deduz a modalidade pelo {@code CODIGO_PAGAMENTO_NFCE} da forma de pagamento; null se não for cartão/PIX. */
    public static TipoTransacaoTef dePagamentoNfce(String codigoNfce) {
        for (TipoTransacaoTef t : values()) {
            if (t.tPag.equals(codigoNfce)) {
                return t;
            }
        }
        return null;
    }
}
