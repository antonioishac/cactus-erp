package br.com.cactusdigital.erp.financeiro.entity;

/** Modalidade do recebível de cartão/PIX; define o prazo padrão quando a taxa de adquirência não informa um. */
public enum ModalidadeRecebivel {
    CREDITO,
    DEBITO,
    PIX;

    /** Do {@code tPag} da NFC-e: 03 crédito, 04 débito, 17 PIX. Outro código não gera recebível (retorna null). */
    public static ModalidadeRecebivel dePagamentoNfce(String codigo) {
        if (codigo == null) {
            return null;
        }
        return switch (codigo) {
            case "03" -> CREDITO;
            case "04" -> DEBITO;
            case "17" -> PIX;
            default -> null;
        };
    }
}
