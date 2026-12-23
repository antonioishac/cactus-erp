package br.com.cactusdigital.erp.fiscal.entity;

/** cSitNFe do resumo: 1 autorizada, 2 denegada, 3 cancelada. */
public enum SituacaoNfeRecebida {
    AUTORIZADA,
    DENEGADA,
    CANCELADA;

    public static SituacaoNfeRecebida deCodigo(String codigo) {
        if (codigo == null) {
            return null;
        }
        return switch (codigo.trim()) {
            case "1" -> AUTORIZADA;
            case "2" -> DENEGADA;
            case "3" -> CANCELADA;
            default -> null;
        };
    }
}
