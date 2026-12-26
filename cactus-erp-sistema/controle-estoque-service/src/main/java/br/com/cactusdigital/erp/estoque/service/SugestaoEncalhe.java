package br.com.cactusdigital.erp.estoque.service;

/** Regra explicável do que fazer com mercadoria a vencer ou parada. Só sugere: não altera preço nem estoque. */
public record SugestaoEncalhe(Acao acao, String motivo) {

    public enum Acao { ACOMPANHAR, PROMOCAO, TRANSFERENCIA, DEVOLUCAO }

    private static final int DIAS_PARA_DEVOLVER = 30;
    private static final int PARADO_PARA_DEVOLVER = 180;

    /**
     * @param diasParaVencer negativo = vencido
     * @param diasAteRuptura previsão de quando o produto acaba; nulo = sem previsão
     */
    public static SugestaoEncalhe vencimento(long diasParaVencer, Integer diasAteRuptura, boolean outroDepositoSemSaldo) {
        if (diasParaVencer < 0) {
            return new SugestaoEncalhe(Acao.DEVOLUCAO, "Vencido: separar e tratar a devolução ou a perda com o fornecedor");
        }
        if (diasAteRuptura != null && diasAteRuptura <= diasParaVencer) {
            return new SugestaoEncalhe(Acao.ACOMPANHAR, "O giro atual consome o estoque antes de vencer");
        }
        if (outroDepositoSemSaldo) {
            return new SugestaoEncalhe(Acao.TRANSFERENCIA, "Há depósito sem saldo deste produto");
        }
        if (diasAteRuptura == null && diasParaVencer > DIAS_PARA_DEVOLVER) {
            return new SugestaoEncalhe(Acao.DEVOLUCAO, "Sem previsão de venda e ainda há prazo para negociar a devolução");
        }
        return new SugestaoEncalhe(Acao.PROMOCAO, "O giro atual não consome o estoque antes de vencer");
    }

    /** @param diasSemSaida nulo = nunca saiu */
    public static SugestaoEncalhe parado(Long diasSemSaida, boolean outroDepositoSemSaldo) {
        if (outroDepositoSemSaldo) {
            return new SugestaoEncalhe(Acao.TRANSFERENCIA, "Há depósito sem saldo deste produto");
        }
        if (diasSemSaida == null || diasSemSaida >= PARADO_PARA_DEVOLVER) {
            return new SugestaoEncalhe(Acao.DEVOLUCAO, "Nunca saiu ou está parado há 6 meses ou mais");
        }
        return new SugestaoEncalhe(Acao.PROMOCAO, "Sem saída no período: uma oferta pode girar o estoque");
    }
}
