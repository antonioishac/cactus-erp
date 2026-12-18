package br.com.cactuserp.pdv.config.log;

/**
 * Contexto da operação em andamento (caixa, operador, cupom) que sai em TODA linha de log, de qualquer thread
 * (tela, agendadores de sincronização/fiscal). Atualizado pela {@code SessaoPdv}; leitura sem lock.
 */
public final class ContextoLog {

    private static volatile String caixa = "-";
    private static volatile String operador = "-";
    private static volatile String cupom = "-";

    private ContextoLog() {
    }

    public static void sessao(String caixaNome, String operadorLogin) {
        caixa = valor(caixaNome);
        operador = valor(operadorLogin);
    }

    public static void cupom(Long idCupom) {
        cupom = idCupom == null ? "-" : String.valueOf(idCupom);
    }

    public static void limpar() {
        caixa = "-";
        operador = "-";
        cupom = "-";
    }

    public static String caixa() {
        return caixa;
    }

    public static String operador() {
        return operador;
    }

    public static String cupom() {
        return cupom;
    }

    private static String valor(String v) {
        return v == null || v.isBlank() ? "-" : v.replaceAll("\\s+", "_");
    }
}
