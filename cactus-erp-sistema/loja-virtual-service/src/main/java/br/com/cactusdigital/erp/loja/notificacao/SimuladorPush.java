package br.com.cactusdigital.erp.loja.notificacao;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Padrão: só registra no log, sem token nem texto. */
@Slf4j
@Component
@ConditionalOnProperty(name = "cactus.loja.push.provedor", havingValue = "simulador", matchIfMissing = true)
public class SimuladorPush implements EnviadorPush {

    @Override
    public void enviar(String token, String titulo, String texto, String imagemUrl, Map<String, String> dados) {
        log.info("Push simulado: {}", dados);
    }
}
