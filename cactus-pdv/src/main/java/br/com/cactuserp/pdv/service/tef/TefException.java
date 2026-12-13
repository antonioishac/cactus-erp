package br.com.cactuserp.pdv.service.tef;

/** Falha de negócio no fluxo TEF cuja mensagem pode ser mostrada ao operador (negada, indisponível, cancelamento recusado). */
public class TefException extends RuntimeException {
    public TefException(String mensagem) {
        super(mensagem);
    }
}
