package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import br.com.cactusdigital.erp.agentes.repository.AgentePropostaRepository;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Pergunta "já propus isto?" sem depender do {@link PropostaService} (que depende do registro de agentes): quebra o
 * ciclo agente → serviço de propostas → registro → agente.
 */
@Component
@RequiredArgsConstructor
public class PropostasExistentes {

    /** Quem já foi proposto (e não desfeito) não é proposto de novo: nem o que o humano rejeitou. */
    private static final EnumSet<SituacaoProposta> VIVAS = EnumSet.of(
            SituacaoProposta.PENDENTE, SituacaoProposta.APROVADA, SituacaoProposta.APLICADA, SituacaoProposta.REJEITADA);

    private final AgentePropostaRepository propostas;

    public boolean jaPropos(Long empresaId, String tipo, Long referenciaId) {
        return propostas.existsByEmpresaIdAndTipoAndReferenciaIdAndSituacaoIn(empresaId, tipo, referenciaId, VIVAS);
    }
}
