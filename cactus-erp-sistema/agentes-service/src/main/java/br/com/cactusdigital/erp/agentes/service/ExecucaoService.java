package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.RegistroAgentes;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.dto.ExecucaoResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloMedido;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Roda um agente numa empresa: confere a chave da IA, o liga/desliga do agente e o limite mensal; registra a execução
 * (com tokens) e transforma o resultado em propostas. Não segura transação durante as chamadas ao modelo.
 */
@Service
@RequiredArgsConstructor
public class ExecucaoService {

    private static final Logger log = LoggerFactory.getLogger(ExecucaoService.class);
    /** Uma rodada "em andamento" há mais que isso é considerada abandonada (queda do serviço) e não bloqueia a próxima. */
    private static final Duration ABANDONO = Duration.ofHours(2);

    private final RegistroAgentes registro;
    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final PropostaService propostas;
    private final AgenteExecucaoRepository execucoes;

    /** Valida e abre a execução (EXECUTANDO). Chamado antes de despachar o trabalho para outra thread. */
    public AgenteExecucao preparar(Long empresaId, String codigo, OrigemExecucao origem) {
        Agente agente = registro.agente(codigo);
        AgenteEmpresa empresa = configuracao.empresa(empresaId);
        if (!empresa.isIaHabilitada()) {
            throw new BusinessException(AgentesErrorCode.IA_DESABILITADA);
        }
        AgenteConfig config = configuracao.config(empresaId, agente);
        if (!config.isAtivo()) {
            throw new BusinessException(AgentesErrorCode.AGENTE_DESLIGADO);
        }
        PerfilModelo perfil = config.getPerfilModelo() != null ? config.getPerfilModelo() : empresa.getPerfilPadrao();
        if (empresa.getLimiteMensalTokens() != null && consumo.tokensNoMes(empresaId) >= empresa.getLimiteMensalTokens()) {
            execucoes.save(nova(empresaId, codigo, origem, perfil, SituacaoExecucao.BLOQUEADA, "Limite mensal de tokens atingido"));
            throw new BusinessException(AgentesErrorCode.LIMITE_MENSAL_ATINGIDO);
        }
        if (execucoes.existsByEmpresaIdAndAgenteAndSituacaoAndInicioAfter(
                empresaId, codigo, SituacaoExecucao.EXECUTANDO, Instant.now().minus(ABANDONO))) {
            throw new BusinessException(AgentesErrorCode.PROPOSTA_SITUACAO_INVALIDA, "Este agente já está em execução");
        }
        return execucoes.save(nova(empresaId, codigo, origem, perfil, SituacaoExecucao.EXECUTANDO, null));
    }

    /** Executa o trabalho de uma execução já aberta. Nunca lança: o resultado fica registrado na própria execução. */
    public ExecucaoResponse processar(Long execucaoId) {
        AgenteExecucao execucao = execucoes.findById(execucaoId).orElseThrow();
        ModeloMedido modelo = null;
        try {
            Agente agente = registro.agente(execucao.getAgente());
            AgenteConfig config = configuracao.config(execucao.getEmpresaId(), agente);
            modelo = new ModeloMedido(roteador.para(execucao.getEmpresaId(), execucao.getPerfilModelo()));
            ResultadoAgente resultado = agente.executar(new ContextoAgente(execucao.getEmpresaId(), config, modelo));
            int geradas = 0;
            for (NovaProposta nova : resultado.propostas()) {
                propostas.registrar(execucao.getEmpresaId(), execucao.getId(), agente.codigo(), config, nova);
                geradas++;
            }
            execucao.setSituacao(SituacaoExecucao.CONCLUIDA);
            execucao.setItensAnalisados(resultado.itensAnalisados());
            execucao.setPropostasGeradas(geradas);
            execucao.setResumo(truncar(resultado.resumo()));
        } catch (RuntimeException e) {
            log.warn("Agente {} falhou na empresa {}", execucao.getAgente(), execucao.getEmpresaId(), e);
            execucao.setSituacao(SituacaoExecucao.FALHOU);
            execucao.setErro(truncar(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        }
        if (modelo != null) {
            execucao.setTokensEntrada(modelo.tokensEntrada());
            execucao.setTokensSaida(modelo.tokensSaida());
        }
        execucao.setFim(Instant.now());
        return ExecucaoResponse.de(execucoes.save(execucao));
    }

    public Page<ExecucaoResponse> listar(Long empresaId, String agente, Pageable pageable) {
        Page<AgenteExecucao> pagina = agente == null
                ? execucoes.findByEmpresaIdOrderByInicioDesc(empresaId, pageable)
                : execucoes.findByEmpresaIdAndAgenteOrderByInicioDesc(empresaId, agente, pageable);
        return pagina.map(ExecucaoResponse::de);
    }

    private static AgenteExecucao nova(Long empresaId, String codigo, OrigemExecucao origem, PerfilModelo perfil,
            SituacaoExecucao situacao, String resumo) {
        Instant agora = Instant.now();
        return AgenteExecucao.builder().empresaId(empresaId).agente(codigo).situacao(situacao).origem(origem)
                .perfilModelo(perfil).inicio(agora).fim(situacao == SituacaoExecucao.EXECUTANDO ? null : agora)
                .resumo(resumo).build();
    }

    private static String truncar(String texto) {
        return texto == null || texto.length() <= 500 ? texto : texto.substring(0, 499) + "…";
    }
}
