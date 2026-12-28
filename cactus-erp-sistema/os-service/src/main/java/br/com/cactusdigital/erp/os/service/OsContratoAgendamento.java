package br.com.cactusdigital.erp.os.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada contrato em sua transação: a falha de um não segura os outros. */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class OsContratoAgendamento {

    private final OsContratoService service;

    /** Sem usuário (agendado) vale para todas as empresas; chamado por um usuário, o filtro limita à empresa dele. */
    @Scheduled(cron = "${cactus.os.contratos.cron:0 15 5 * * *}")
    public int gerarVencidas() {
        int geradas = 0;
        for (Long id : service.idsVencidos()) {
            try {
                if (service.gerar(id)) {
                    geradas++;
                }
            } catch (RuntimeException e) {
                log.error("Falha ao gerar OS do contrato {}", id, e);
            }
        }
        return geradas;
    }
}
