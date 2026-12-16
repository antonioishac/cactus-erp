package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Apaga, de madrugada, alertas cuja última ocorrência passou do prazo de retenção (as leituras vão junto, por FK). */
@Component
public class AlertaRetencaoAgendamento {

    private static final Logger log = LoggerFactory.getLogger(AlertaRetencaoAgendamento.class);

    private final AlertaHistoricoRepository alertas;
    private final long retencaoDias;

    public AlertaRetencaoAgendamento(
            AlertaHistoricoRepository alertas, @Value("${cactus.mobile.alertas.retencao-dias:90}") long retencaoDias) {
        this.alertas = alertas;
        this.retencaoDias = retencaoDias;
    }

    @Scheduled(cron = "0 15 3 * * *")
    @TarefaUnica("mobile-retencao-alertas")
    @Transactional
    public void apagarAntigos() {
        int apagados = alertas.apagarAnterioresA(Instant.now().minus(Duration.ofDays(retencaoDias)));
        if (apagados > 0) {
            log.info("Retenção de alertas: {} registro(s) apagado(s)", apagados);
        }
    }
}
