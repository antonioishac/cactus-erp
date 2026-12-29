package br.com.cactusdigital.erp.loja.notificacao;

import br.com.cactusdigital.erp.common.email.SmtpCliente;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.stereotype.Component;

/**
 * Envio real por SMTP ({@link SmtpCliente} do common), em texto + HTML quando o corpo é HTML. Só existe quando {@code cactus.loja.email.smtp.host} está
 * configurado; sem ele vale o {@link LogEnviadorEmail}. Falha lança exceção — o despachante da outbox tenta de novo.
 */
@Component
@Primary
@Conditional(SmtpEnviadorEmail.HostConfigurado.class)
public class SmtpEnviadorEmail implements EnviadorEmail {

    /** Liga o envio real só com host preenchido: variável de ambiente vazia (padrão do compose) mantém desligado. */
    static class HostConfigurado implements Condition {
        @Override
        public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadados) {
            return !contexto.getEnvironment().getProperty("cactus.loja.email.smtp.host", "").isBlank();
        }
    }

    @Value("${cactus.loja.email.smtp.host}")
    private String host;

    @Value("${cactus.loja.email.smtp.port:587}")
    private int porta;

    /** STARTTLS (587), SSL (465, TLS implícito) ou NONE (só para servidor de teste local). */
    @Value("${cactus.loja.email.smtp.security:STARTTLS}")
    private String seguranca;

    @Value("${cactus.loja.email.smtp.user:}")
    private String usuario;

    @Value("${cactus.loja.email.smtp.password:}")
    private String senha;

    @Value("${cactus.loja.email.from:nao-responda@localhost}")
    private String remetente;

    @Value("${cactus.loja.email.from-name:}")
    private String nomeRemetente;

    /** Configuração errada derruba a subida em vez de enviar sem TLS ou falhar mensagem por mensagem. */
    @PostConstruct
    void validar() {
        cliente().validar();
    }

    private SmtpCliente cliente() {
        return new SmtpCliente(host, porta, seguranca, usuario, senha, remetente, nomeRemetente);
    }

    @Override
    public void enviar(String destinatario, String assunto, String corpo) {
        enviar(destinatario, assunto, corpo, null, null);
    }

    @Override
    public void enviar(String destinatario, String assunto, String corpo, String nomeDaLoja, String responderPara) {
        String html = EmailHtml.ehHtml(corpo) ? corpo : null;
        String texto = html != null ? EmailHtml.paraTexto(html) : corpo;
        cliente().enviar(destinatario, assunto, texto, html, nomeDaLoja, responderPara);
    }
}
