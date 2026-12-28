package br.com.cactusdigital.erp.loja.notificacao;

/** Porta de envio de e-mail transacional (SMTP/SES/SendGrid). Lança exceção em falha para o despachante tentar de novo. */
public interface EnviadorEmail {

    void enviar(String destinatario, String assunto, String corpo);

    /** Com a identidade da loja; {@code null} mantém o padrão. Implementação sem cabeçalhos ignora os dois. */
    default void enviar(String destinatario, String assunto, String corpo, String nomeRemetente, String responderPara) {
        enviar(destinatario, assunto, corpo);
    }
}
