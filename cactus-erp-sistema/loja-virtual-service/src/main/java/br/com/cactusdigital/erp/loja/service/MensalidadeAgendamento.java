package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rotina diária: garante a mensalidade do mês e suspende quem passou da carência. */
@Slf4j
@Component
@RequiredArgsConstructor
public class MensalidadeAgendamento {

    private final MensalidadeService service;
    private final MensalidadeAvisoService aviso;

    @TarefaUnica("mensalidade-loja")
    @Scheduled(cron = "${cactus.loja.mensalidade.cron:0 30 3 * * *}")
    public void rodar() {
        // Cada etapa isolada: a falha de uma não impede as outras (e a próxima rodada tenta de novo).
        executar("geração", () -> service.gerar(YearMonth.now()));
        executar("aviso de vencidas", () -> aviso.avisarVencidas(LocalDate.now()));
        executar("suspensão", () -> service.suspenderInadimplentes(LocalDate.now()));
    }

    private void executar(String etapa, Runnable acao) {
        try {
            acao.run();
        } catch (RuntimeException e) {
            log.error("Mensalidades: falha na etapa de {}", etapa, e);
        }
    }
}
