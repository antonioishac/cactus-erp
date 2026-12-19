package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.agente.AplicadorProposta;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.RegistroAgentes;
import br.com.cactusdigital.erp.agentes.dto.LoteResultado;
import br.com.cactusdigital.erp.agentes.dto.PropostaResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.AgentePropostaAnexo;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.repository.AgentePropostaAnexoRepository;
import br.com.cactusdigital.erp.agentes.repository.AgentePropostaRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Ciclo de vida da proposta. O que muda o ERP acontece só em {@link #aplicar}, sempre pelo aplicador do tipo (APIs
 * existentes do serviço de destino), com auditoria de quem decidiu. Falha ao aplicar vira FALHOU, nunca meia-mudança
 * silenciosa, e pode ser tentada de novo.
 */
@Service
@RequiredArgsConstructor
public class PropostaService {

    private static final Logger log = LoggerFactory.getLogger(PropostaService.class);
    private final AgentePropostaRepository propostas;
    private final AgentePropostaAnexoRepository anexos;
    private final RegistroAgentes registro;

    /** Persiste a proposta; com AUTO e confiança suficiente já aplica (como "sistema"). */
    public AgenteProposta registrar(Long empresaId, Long execucaoId, String agente, AgenteConfig config, NovaProposta nova) {
        boolean aplicavel = config.getPolitica() != PoliticaAgente.SOMENTE_SUGERIR;
        AgenteProposta p = propostas.save(AgenteProposta.builder()
                .empresaId(empresaId).execucaoId(execucaoId).agente(agente).tipo(nova.tipo())
                .referenciaTipo(nova.referenciaTipo()).referenciaId(nova.referenciaId())
                .titulo(truncar(nova.titulo(), 200)).descricao(truncar(nova.descricao(), 1000))
                .payload(nova.payloadJson()).evidencia(nova.evidenciaJson()).confianca(nova.confianca())
                .aplicavel(aplicavel).situacao(SituacaoProposta.PENDENTE).build());
        if (nova.anexo() != null) {
            anexos.save(AgentePropostaAnexo.builder().propostaId(p.getId())
                    .contentType(nova.anexo().contentType()).conteudo(nova.anexo().conteudo()).build());
        }
        boolean automatica = config.getPolitica() == PoliticaAgente.AUTO && nova.confianca() != null
                && nova.confianca().compareTo(config.getConfiancaMinima()) >= 0;
        return automatica ? aplicar(p, "sistema (automático)", "Aplicada automaticamente: confiança "
                + nova.confianca() + " >= " + config.getConfiancaMinima()) : p;
    }

    public Page<PropostaResponse> listar(Long empresaId, String agente, SituacaoProposta situacao, Pageable pageable) {
        return propostas.buscar(empresaId, agente, situacao, pageable).map(p -> PropostaResponse.de(p, anexos.findByPropostaId(p.getId()).isPresent()));
    }

    public PropostaResponse buscar(Long empresaId, Long id) {
        AgenteProposta p = daEmpresa(empresaId, id);
        return PropostaResponse.de(p, anexos.findByPropostaId(p.getId()).isPresent());
    }

    public Optional<AgentePropostaAnexo> anexo(Long empresaId, Long id) {
        return anexos.findByPropostaId(daEmpresa(empresaId, id).getId());
    }

    public PropostaResponse aprovar(Long empresaId, Long id, String login) {
        AgenteProposta p = daEmpresa(empresaId, id);
        exigirSituacao(p, SituacaoProposta.PENDENTE, SituacaoProposta.FALHOU);
        if (!p.isAplicavel()) {
            throw new BusinessException(AgentesErrorCode.PROPOSTA_NAO_APLICAVEL);
        }
        return PropostaResponse.de(aplicar(p, login, null), true);
    }

    public PropostaResponse rejeitar(Long empresaId, Long id, String login, String motivo) {
        AgenteProposta p = daEmpresa(empresaId, id);
        exigirSituacao(p, SituacaoProposta.PENDENTE, SituacaoProposta.FALHOU);
        p.setSituacao(SituacaoProposta.REJEITADA);
        p.setDecididoPor(login);
        p.setDecididoEm(Instant.now());
        p.setMotivo(truncar(motivo, 500));
        return PropostaResponse.de(propostas.save(p), anexos.findByPropostaId(p.getId()).isPresent());
    }

    public PropostaResponse reverter(Long empresaId, Long id, String login, String motivo) {
        AgenteProposta p = daEmpresa(empresaId, id);
        exigirSituacao(p, SituacaoProposta.APLICADA);
        AplicadorProposta aplicador = registro.aplicador(p.getTipo());
        try {
            aplicador.reverter(p);
            p.setSituacao(SituacaoProposta.REVERTIDA);
            p.setMotivo(truncar(motivo, 500));
        } catch (RuntimeException e) {
            log.warn("Falha ao reverter proposta {}", id, e);
            throw new BusinessException(AgentesErrorCode.FALHA_APLICAR, "Falha ao desfazer: " + e.getMessage());
        }
        p.setDecididoPor(login);
        p.setDecididoEm(Instant.now());
        return PropostaResponse.de(propostas.save(p), anexos.findByPropostaId(p.getId()).isPresent());
    }

    public LoteResultado aprovarLote(Long empresaId, List<Long> ids, String login) {
        List<PropostaResponse> resultado = new ArrayList<>();
        int aplicadas = 0;
        int falhas = 0;
        for (AgenteProposta p : propostas.findByIdInAndEmpresaId(ids, empresaId)) {
            if (!p.isAplicavel() || !(p.getSituacao() == SituacaoProposta.PENDENTE || p.getSituacao() == SituacaoProposta.FALHOU)) {
                continue;
            }
            AgenteProposta depois = aplicar(p, login, null);
            if (depois.getSituacao() == SituacaoProposta.APLICADA) {
                aplicadas++;
            } else {
                falhas++;
            }
            resultado.add(PropostaResponse.de(depois, true));
        }
        return new LoteResultado(aplicadas, falhas, resultado);
    }

    private AgenteProposta aplicar(AgenteProposta p, String login, String motivo) {
        AplicadorProposta aplicador = registro.aplicador(p.getTipo());
        AgentePropostaAnexo anexo = anexos.findByPropostaId(p.getId()).orElse(null);
        p.setDecididoPor(login);
        p.setDecididoEm(Instant.now());
        try {
            aplicador.aplicar(p, anexo != null ? anexo.getConteudo() : null, anexo != null ? anexo.getContentType() : null);
            p.setSituacao(SituacaoProposta.APLICADA);
            p.setAplicadoEm(Instant.now());
            p.setMotivo(truncar(motivo, 500));
        } catch (RuntimeException e) {
            log.warn("Falha ao aplicar proposta {} ({})", p.getId(), p.getTipo(), e);
            p.setSituacao(SituacaoProposta.FALHOU);
            p.setMotivo(truncar("Falha ao aplicar: " + e.getMessage(), 500));
        }
        return propostas.save(p);
    }

    private AgenteProposta daEmpresa(Long empresaId, Long id) {
        return propostas.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.PROPOSTA_NAO_ENCONTRADA));
    }

    private static void exigirSituacao(AgenteProposta p, SituacaoProposta... permitidas) {
        for (SituacaoProposta s : permitidas) {
            if (p.getSituacao() == s) {
                return;
            }
        }
        throw new BusinessException(AgentesErrorCode.PROPOSTA_SITUACAO_INVALIDA);
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
