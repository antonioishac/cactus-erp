package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.GerarRequest;
import br.com.cactusdigital.erp.financeiro.repository.TituloRecorrenteRepository;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rotina diária: gera os títulos recorrentes do mês corrente. Repetir a rodada não duplica. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TituloRecorrenteAgendamento {

    private final TituloRecorrenteService service;
    private final TituloRecorrenteRepository repository;

    @TarefaUnica("titulos-recorrentes")
    @Scheduled(cron = "${cactus.financeiro.recorrentes.cron:0 15 4 * * *}")
    public void rodar() {
        YearMonth mes = YearMonth.now();
        // Uma transação por empresa: a falha de uma não desfaz as outras, e a rodada de amanhã tenta de novo.
        for (Long empresaId : repository.empresasComModeloAtivo()) {
            try {
                var resultado = service.gerar(new GerarRequest(empresaId, mes));
                if (resultado.gerados() > 0) {
                    log.info("Recorrentes {}: empresa {} recebeu {} título(s)", mes, empresaId, resultado.gerados());
                }
            } catch (RuntimeException e) {
                log.error("Recorrentes {}: falha na empresa {}", mes, empresaId, e);
            }
        }
    }
}
