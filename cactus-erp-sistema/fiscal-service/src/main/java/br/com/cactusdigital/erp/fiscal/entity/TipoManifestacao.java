package br.com.cactusdigital.erp.fiscal.entity;

/**
 * Eventos da manifestação do destinatário. A ciência (210210) não é conclusiva: depois dela ainda cabe confirmar,
 * desconhecer ou declarar não realizada. Os três últimos são conclusivos (um só por NF-e).
 */
public enum TipoManifestacao {
    CIENCIA("210210", false, false, SituacaoManifestacaoDfe.CIENCIA),
    CONFIRMACAO("210200", true, false, SituacaoManifestacaoDfe.CONFIRMADA),
    DESCONHECIMENTO("210220", true, false, SituacaoManifestacaoDfe.DESCONHECIDA),
    NAO_REALIZADA("210240", true, true, SituacaoManifestacaoDfe.NAO_REALIZADA);

    private final String codigo;
    private final boolean conclusiva;
    private final boolean exigeJustificativa;
    private final SituacaoManifestacaoDfe situacaoResultante;

    TipoManifestacao(String codigo, boolean conclusiva, boolean exigeJustificativa, SituacaoManifestacaoDfe situacaoResultante) {
        this.codigo = codigo;
        this.conclusiva = conclusiva;
        this.exigeJustificativa = exigeJustificativa;
        this.situacaoResultante = situacaoResultante;
    }

    public String codigo() {
        return codigo;
    }

    public boolean conclusiva() {
        return conclusiva;
    }

    /** Só a "operação não realizada" (210240) exige xJust (15 a 255 caracteres). */
    public boolean exigeJustificativa() {
        return exigeJustificativa;
    }

    public SituacaoManifestacaoDfe situacaoResultante() {
        return situacaoResultante;
    }
}
