package br.com.cactuserp.pdv.service.tef;

/** Resposta do cliente TEF a uma operação (pagamento, cancelamento ou consulta). */
public record RespostaTef(Resultado resultado, String nsu, String nsuHost, String autorizacao, String bandeira,
                          String rede, String codigoRetorno, String mensagem,
                          String comprovanteLoja, String comprovanteCliente) {

    public enum Resultado { APROVADA, NEGADA, TIMEOUT, ERRO }

    public boolean aprovada() {
        return resultado == Resultado.APROVADA;
    }

    /** Resultado desconhecido: o host pode ter processado — nunca tratar como negada. */
    public boolean incerta() {
        return resultado == Resultado.TIMEOUT || resultado == Resultado.ERRO;
    }

    public static RespostaTef negada(String codigo, String mensagem) {
        return new RespostaTef(Resultado.NEGADA, null, null, null, null, null, codigo, mensagem, null, null);
    }

    public static RespostaTef timeout(String mensagem) {
        return new RespostaTef(Resultado.TIMEOUT, null, null, null, null, null, null, mensagem, null, null);
    }

    public static RespostaTef erro(String mensagem) {
        return new RespostaTef(Resultado.ERRO, null, null, null, null, null, null, mensagem, null, null);
    }
}
