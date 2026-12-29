package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.common.email.SmtpCliente;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * E-mail do aviso de margem baixa. Desligado sem host SMTP ou sem destinatários para a empresa. Os destinatários são
 * por empresa ({@code 1:a@x.com,b@x.com;2:c@y.com}) para nada de uma ir a outra; o corpo não leva valores.
 */
@Component
public class AvisoMargemEmail {

    private static final Logger log = LoggerFactory.getLogger(AvisoMargemEmail.class);
    private static final int MAX_LINHAS = 50;

    private final SmtpCliente smtp;
    private final Map<Long, List<String>> destinatarios;

    public AvisoMargemEmail(@Value("${cactus.mobile.email.smtp.host:}") String host,
            @Value("${cactus.mobile.email.smtp.port:587}") int porta,
            @Value("${cactus.mobile.email.smtp.security:STARTTLS}") String seguranca,
            @Value("${cactus.mobile.email.smtp.user:}") String usuario,
            @Value("${cactus.mobile.email.smtp.password:}") String senha,
            @Value("${cactus.mobile.email.from:}") String remetente,
            @Value("${cactus.mobile.email.margem-destinatarios:}") String destinatarios) {
        this.smtp = host.isBlank() ? null
                : new SmtpCliente(host, porta, seguranca, usuario, senha, remetente, "Cactus ERP");
        if (smtp != null) {
            smtp.validar();
        }
        this.destinatarios = ler(destinatarios);
    }

    private static Map<Long, List<String>> ler(String texto) {
        Map<Long, List<String>> porEmpresa = new HashMap<>();
        for (String grupo : texto.split(";")) {
            if (grupo.isBlank()) {
                continue;
            }
            String[] partes = grupo.split(":", 2);
            if (partes.length != 2 || !partes[0].trim().matches("[0-9]+")) {
                throw new IllegalStateException("Destinatários do aviso de margem: use empresaId:email,email;...");
            }
            List<String> emails = porEmpresa.computeIfAbsent(Long.valueOf(partes[0].trim()), k -> new ArrayList<>());
            for (String email : partes[1].split(",")) {
                if (!email.isBlank()) {
                    emails.add(email.trim());
                }
            }
        }
        return porEmpresa;
    }

    /** Falha de envio só é registrada: o alerta continua no histórico do sistema. */
    public void avisar(Long empresaId, List<String> produtos) {
        List<String> para = destinatarios.getOrDefault(empresaId, List.of());
        if (smtp == null || para.isEmpty() || produtos.isEmpty()) {
            return;
        }
        StringBuilder corpo = new StringBuilder("Há produtos com margem abaixo do alvo do perfil de preço:\n\n");
        produtos.stream().limit(MAX_LINHAS).forEach(p -> corpo.append("- ").append(p).append('\n'));
        if (produtos.size() > MAX_LINHAS) {
            corpo.append("... e mais ").append(produtos.size() - MAX_LINHAS).append('\n');
        }
        corpo.append("\nAbra o sistema em Produção > Perfis de preço para ver os detalhes.\n");
        for (String email : para) {
            try {
                smtp.enviar(email, "Cactus ERP: margem abaixo do alvo", corpo.toString(), null, null, null);
            } catch (RuntimeException e) {
                // sem o endereço no log
                log.warn("Falha no e-mail de margem da empresa {}: {}", empresaId, e.getClass().getSimpleName());
            }
        }
    }
}
