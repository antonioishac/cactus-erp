package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rodada agendada: só empresas com a IA ligada e só agentes ativos. Uma empresa/agente com problema não derruba as demais. */
@Component
@RequiredArgsConstructor
public class AgentesAgendamento {

    private static final Logger log = LoggerFactory.getLogger(AgentesAgendamento.class);

    private final ConfiguracaoAgentesService configuracao;
    private final ExecucaoService execucao;

    @Scheduled(cron = "${cactus.agentes.agendamento.cron}")
    @TarefaUnica("agentes-rodada-agendada")
    public void rodar() {
        for (AgenteEmpresa empresa : configuracao.empresasComIa()) {
            for (AgenteConfig config : configuracao.agentesAtivos(empresa.getEmpresaId())) {
                try {
                    var aberta = execucao.preparar(empresa.getEmpresaId(), config.getAgente(), OrigemExecucao.AGENDADA);
                    execucao.processar(aberta.getId());
                } catch (RuntimeException e) {
                    log.info("Rodada agendada pulada (empresa {}, agente {}): {}", empresa.getEmpresaId(), config.getAgente(), e.getMessage());
                }
            }
        }
    }
}
