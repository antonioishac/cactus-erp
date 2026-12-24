package br.com.cactusdigital.erp.common.report;

/**
 * Coluna de um relatório dinâmico. {@code chave} é o nome do componente do record (ou a chave do mapa).
 *
 * @param somavel entra nos subtotais e totais (não use em percentual nem preço unitário)
 * @param sigilosa custo/margem/lucro: só existe para quem tem {@link PermissaoCusto}
 */
public record ColunaRelatorio(String chave, String titulo, Tipo tipo, boolean somavel, boolean sigilosa) {

    public enum Tipo { TEXTO, NUMERO, MOEDA, DATA }

    public static ColunaRelatorio texto(String chave, String titulo) {
        return new ColunaRelatorio(chave, titulo, Tipo.TEXTO, false, false);
    }

    public static ColunaRelatorio data(String chave, String titulo) {
        return new ColunaRelatorio(chave, titulo, Tipo.DATA, false, false);
    }

    public static ColunaRelatorio numero(String chave, String titulo, boolean somavel) {
        return new ColunaRelatorio(chave, titulo, Tipo.NUMERO, somavel, false);
    }

    public static ColunaRelatorio moeda(String chave, String titulo, boolean somavel) {
        return new ColunaRelatorio(chave, titulo, Tipo.MOEDA, somavel, false);
    }

    public ColunaRelatorio comoSigilosa() {
        return new ColunaRelatorio(chave, titulo, tipo, somavel, true);
    }
}
