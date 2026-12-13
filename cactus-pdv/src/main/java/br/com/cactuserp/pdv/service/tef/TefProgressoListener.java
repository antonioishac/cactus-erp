package br.com.cactuserp.pdv.service.tef;

/**
 * Canal de progresso/cancelamento entre o fluxo de venda TEF (thread de fundo) e a tela. O cancelamento é um
 * <b>pedido</b>: só é honrado entre etapas (nunca no meio de uma chamada ao host/PIN pad, que não é abortável pelo
 * contrato {@link ClienteTef}); ao honrar, as transações já aprovadas são desfeitas (NCN).
 */
public interface TefProgressoListener {

    TefProgressoListener NENHUM = new TefProgressoListener() {
        @Override
        public void etapa(String mensagem) {
        }

        @Override
        public boolean cancelamentoSolicitado() {
            return false;
        }
    };

    /** Nova etapa (texto para o operador). Pode ser chamado de qualquer thread. */
    void etapa(String mensagem);

    boolean cancelamentoSolicitado();
}
