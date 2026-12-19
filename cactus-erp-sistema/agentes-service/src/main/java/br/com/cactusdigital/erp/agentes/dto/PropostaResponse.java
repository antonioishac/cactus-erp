package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import java.math.BigDecimal;
import java.time.Instant;

public record PropostaResponse(
        Long id, String agente, String tipo, String referenciaTipo, Long referenciaId, String titulo, String descricao,
        String payload, String evidencia, BigDecimal confianca, boolean aplicavel, boolean temAnexo,
        SituacaoProposta situacao, String decididoPor, Instant decididoEm, Instant aplicadoEm, String motivo, Instant criadaEm) {

    public static PropostaResponse de(AgenteProposta p, boolean temAnexo) {
        return new PropostaResponse(p.getId(), p.getAgente(), p.getTipo(), p.getReferenciaTipo(), p.getReferenciaId(),
                p.getTitulo(), p.getDescricao(), p.getPayload(), p.getEvidencia(), p.getConfianca(), p.isAplicavel(), temAnexo,
                p.getSituacao(), p.getDecididoPor(), p.getDecididoEm(), p.getAplicadoEm(), p.getMotivo(), p.getDataCriacao());
    }
}
