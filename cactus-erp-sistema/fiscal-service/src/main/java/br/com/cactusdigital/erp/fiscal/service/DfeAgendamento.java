package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import br.com.cactusdigital.erp.fiscal.repository.DfeControleNsuRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DfeProperties;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Job da distribuição DF-e. <b>Desligado por padrão</b>: só existe com {@code cactus.fiscal.dfe.agendamento.habilitado=true}
 * e só consulta empresas marcadas para o agendamento. Cada empresa passa pelas mesmas regras da consulta manual
 * (trava de homologação, intervalo mínimo, último NSU); o job apenas pula quem ainda está dentro do intervalo, sem nem
 * chamar o serviço. Falha em uma empresa nunca impede as demais e nunca é repetida na mesma rodada.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "cactus.fiscal.dfe.agendamento", name = "habilitado", havingValue = "true")
public class DfeAgendamento {

    private static final Logger log = LoggerFactory.getLogger(DfeAgendamento.class);

    private final DfeControleNsuRepository controleRepository;
    private final DistribuicaoDfeService service;
    private final DfeProperties properties;
    private final Clock relogio;

    @Scheduled(cron = "${cactus.fiscal.dfe.agendamento.cron:0 15 * * * *}")
    @TarefaUnica("fiscal-dfe-distribuicao")
    public void rodar() {
        Instant agora = relogio.instant();
        for (DfeControleNsu controle : controleRepository.findByAgendamentoAtivoTrueOrderByIdAsc()) {
            if (controle.bloqueadoEm(agora)) {
                continue;
            }
            try {
                var resultado = service.consultarNovos(controle.getEmpresaId());
                log.info("DF-e agendado, empresa {}: cStat {}, {} novos", controle.getEmpresaId(), resultado.codigoStatus(), resultado.documentosNovos());
            } catch (RuntimeException ex) {
                log.warn("DF-e agendado pulado (empresa {}): {}", controle.getEmpresaId(), ex.getMessage());
            }
        }
    }
}
