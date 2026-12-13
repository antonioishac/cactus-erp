package br.com.cactuserp.pdv.service.tef;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Porta para o cliente TEF (a camada que fala com o PIN pad/adquirente). O PDV só conhece esta interface;
 * implementações: {@code TefHiperlinkClient} (real, contrato ainda NÃO homologado) e {@code ClienteTefSimulado}
 * (determinístico, para desenvolvimento/homologação interna e testes).
 *
 * <p>Contrato de segurança: {@link #efetuar} e {@link #cancelar} nunca lançam — falha de comunicação vira
 * {@link RespostaTef.Resultado#TIMEOUT}/{@code ERRO}. {@link #confirmar}/{@link #desfazer} são idempotentes
 * (repetir após sucesso devolve {@code true}) e devolvem {@code false} (ou lançam) quando o host não respondeu.
 */
public interface ClienteTef {

    /** Identificação do cliente para logs/telas ("SIMULADO", "HIPERLINK"). */
    String nome();

    /** Pedido de pagamento. A {@code referencia} é a chave de idempotência: repetir devolve a mesma resposta. */
    RespostaTef efetuar(Solicitacao solicitacao);

    /** CNF — confirma a transação aprovada (a venda foi gravada). */
    boolean confirmar(Referencia ref);

    /** NCN — desfaz a transação aprovada (a venda NÃO foi concluída). */
    boolean desfazer(Referencia ref);

    /** CNC — cancela/estorna uma transação já confirmada (cancelamento de venda). */
    RespostaTef cancelar(Referencia ref);

    /**
     * Consulta o que o host sabe sobre uma referência (recuperação após timeout/crash).
     * Vazio = o host garante que não existe transação; lança {@link TefIndisponivelException} se não deu para saber.
     */
    Optional<RespostaTef> consultar(String referencia) throws TefIndisponivelException;

    record Solicitacao(String referencia, br.com.cactuserp.pdv.entity.TipoTransacaoTef tipo, BigDecimal valor,
                       int parcelas, Long idCupom) {}

    record Referencia(String referencia, String nsu, String nsuHost, BigDecimal valor) {}

    class TefIndisponivelException extends Exception {
        public TefIndisponivelException(String mensagem, Throwable causa) {
            super(mensagem, causa);
        }

        public TefIndisponivelException(String mensagem) {
            super(mensagem);
        }
    }
}
