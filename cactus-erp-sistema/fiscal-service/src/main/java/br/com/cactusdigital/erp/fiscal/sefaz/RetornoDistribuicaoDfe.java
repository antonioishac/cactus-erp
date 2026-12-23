package br.com.cactusdigital.erp.fiscal.sefaz;

import java.util.List;

/**
 * Retorno interpretado de uma consulta à distribuição DF-e (retDistDFeInt).
 *
 * @param codigoStatus cStat: 138 documentos localizados, 137 nenhum documento, 656 consumo indevido, outros = rejeição.
 * @param ultimoNsu ultNSU devolvido (maior NSU entregue neste lote).
 * @param maximoNsu maxNSU existente na base da SEFAZ para o interessado.
 */
public record RetornoDistribuicaoDfe(
        String codigoStatus,
        String motivo,
        String ultimoNsu,
        String maximoNsu,
        List<DocumentoDistribuido> documentos) {

    public static final String DOCUMENTOS_LOCALIZADOS = "138";
    public static final String NENHUM_DOCUMENTO = "137";
    public static final String CONSUMO_INDEVIDO = "656";

    public RetornoDistribuicaoDfe {
        documentos = documentos == null ? List.of() : List.copyOf(documentos);
    }
}
