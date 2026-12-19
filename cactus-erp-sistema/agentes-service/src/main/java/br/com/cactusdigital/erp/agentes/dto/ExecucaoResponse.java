package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import java.time.Instant;

public record ExecucaoResponse(
        Long id, String agente, SituacaoExecucao situacao, OrigemExecucao origem, PerfilModelo perfilModelo,
        Instant inicio, Instant fim, int itensAnalisados, int propostasGeradas, long tokensEntrada, long tokensSaida,
        String resumo, String erro) {

    public static ExecucaoResponse de(AgenteExecucao e) {
        return new ExecucaoResponse(e.getId(), e.getAgente(), e.getSituacao(), e.getOrigem(), e.getPerfilModelo(), e.getInicio(),
                e.getFim(), e.getItensAnalisados(), e.getPropostasGeradas(), e.getTokensEntrada(), e.getTokensSaida(),
                e.getResumo(), e.getErro());
    }
}
