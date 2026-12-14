package br.com.cactusdigital.erp.loja.notificacao;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Enviador de desenvolvimento: só registra no log (sem SMTP). Trocar por um enviador real em produção. */
@Slf4j
@Component
public class LogEnviadorEmail implements EnviadorEmail {

    @Override
    public void enviar(String destinatario, String assunto, String corpo) {
        log.info("[E-MAIL SIMULADO] para={} assunto={}", destinatario, assunto);
    }
}
