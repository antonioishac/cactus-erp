package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rotina diária: garante a mensalidade do mês e suspende quem passou da carência. */
@Component
@RequiredArgsConstructor
public class MensalidadeAgendamento {

    private final MensalidadeService service;
    private final MensalidadeAvisoService aviso;

    @TarefaUnica("mensalidade-loja")
    @Scheduled(cron = "${cactus.loja.mensalidade.cron:0 30 3 * * *}")
    public void rodar() {
        service.gerar(YearMonth.now());
        aviso.avisarVencidas(LocalDate.now());
        service.suspenderInadimplentes(LocalDate.now());
    }
}
