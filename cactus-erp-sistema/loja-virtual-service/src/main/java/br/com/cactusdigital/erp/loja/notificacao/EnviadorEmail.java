package br.com.cactusdigital.erp.loja.notificacao;

/** Porta de envio de e-mail transacional (SMTP/SES/SendGrid). Lança exceção em falha para o despachante tentar de novo. */
public interface EnviadorEmail {

    void enviar(String destinatario, String assunto, String corpo);
}
