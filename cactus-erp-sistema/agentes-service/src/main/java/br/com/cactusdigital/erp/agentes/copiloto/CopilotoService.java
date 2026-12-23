package br.com.cactusdigital.erp.agentes.copiloto;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.service.ConfiguracaoAgentesService;
import br.com.cactusdigital.erp.agentes.service.ConsumoService;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * "Pergunte ao ERP": o usuário faz uma pergunta em português e o modelo responde consultando as ferramentas de leitura.
 * Respeita a mesma chave de IA e o mesmo limite mensal de tokens dos agentes, e cada pergunta vira uma execução
 * (consumo auditável por empresa).
 */
@Slf4j
@Service
public class CopilotoService {

    public static final String CODIGO = "PERGUNTE_ERP";

    static final String SISTEMA = """
            Você é o assistente do Cactus ERP e responde ao administrador da empresa, em português do Brasil, de forma curta e direta.
            Regras:
            - Responda SOMENTE com dados obtidos pelas ferramentas. Nunca invente números, produtos, datas ou nomes.
            - Se a ferramenta devolver erro, falta de permissão ou dados vazios, diga isso com franqueza.
            - Se a pergunta não puder ser respondida pelas ferramentas disponíveis, diga o que você consegue consultar: faturamento,
              ranking por produto/vendedor/forma de pagamento, valor de estoque e compras por fornecedor.
            - Você só consulta; não executa nem altera nada no sistema.
            - Valores em reais (R$) com duas casas; datas no formato DD/MM/AAAA.
            Hoje é %s.""";

    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final AgenteExecucaoRepository execucoes;
    private final EscopoUsuario escopo;
    private final String biUrl;

    public CopilotoService(ConfiguracaoAgentesService configuracao, ConsumoService consumo, ModeloRouter roteador,
            AgenteExecucaoRepository execucoes, EscopoUsuario escopo,
            @Value("${cactus.clients.business-intelligence-service.base-url}") String biUrl) {
        this.configuracao = configuracao;
        this.consumo = consumo;
        this.roteador = roteador;
        this.execucoes = execucoes;
        this.escopo = escopo;
        this.biUrl = biUrl;
    }

    public record Resposta(String resposta, List<String> ferramentasUsadas, long tokensEntrada, long tokensSaida) {
    }

    public Resposta perguntar(String pergunta) {
        if (pergunta == null || pergunta.isBlank() || pergunta.length() > 1000) {
            throw new BusinessException(AgentesErrorCode.PERGUNTA_INVALIDA);
        }
        Long empresaId = escopo.empresaId();
        AgenteEmpresa empresa = configuracao.empresa(empresaId);
        if (!empresa.isIaHabilitada()) {
            throw new BusinessException(AgentesErrorCode.IA_DESABILITADA);
        }
        PerfilModelo perfil = empresa.getPerfilPadrao();
        if (empresa.getLimiteMensalTokens() != null && consumo.tokensNoMes(empresaId) >= empresa.getLimiteMensalTokens()) {
            throw new BusinessException(AgentesErrorCode.LIMITE_MENSAL_ATINGIDO);
        }
        ModeloLinguagem modelo = roteador.para(empresaId, perfil);
        FerramentasErp ferramentas = new FerramentasErp(clienteDoUsuario(), empresaId);
        AgenteExecucao execucao = AgenteExecucao.builder().empresaId(empresaId).agente(CODIGO).origem(OrigemExecucao.MANUAL)
                .perfilModelo(perfil).situacao(SituacaoExecucao.EXECUTANDO).inicio(Instant.now()).build();
        execucao = execucoes.save(execucao);
        try {
            RespostaModelo resposta = modelo.conversarComFerramentas(
                    SISTEMA.formatted(LocalDate.now()), pergunta.trim(), ferramentas);
            execucao.setSituacao(SituacaoExecucao.CONCLUIDA);
            execucao.setTokensEntrada(resposta.tokensEntrada());
            execucao.setTokensSaida(resposta.tokensSaida());
            execucao.setResumo(limitar(pergunta.trim()));
            return new Resposta(resposta.texto().trim(), ferramentas.usadas(), resposta.tokensEntrada(), resposta.tokensSaida());
        } catch (RuntimeException e) {
            log.warn("Pergunte ao ERP falhou (empresa {})", empresaId, e);
            execucao.setSituacao(SituacaoExecucao.FALHOU);
            execucao.setErro(limitar(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
            throw new BusinessException(AgentesErrorCode.MODELO_INDISPONIVEL);
        } finally {
            execucao.setFim(Instant.now());
            execucoes.save(execucao);
        }
    }

    /** Cliente do BI com o token do usuário que perguntou: a permissão e a empresa dele valem nas consultas. */
    private RestClient clienteDoUsuario() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth != null && auth.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
        }
        return RestClient.builder().baseUrl(biUrl).defaultHeader("Authorization", "Bearer " + jwt.getTokenValue()).build();
    }

    private static String limitar(String texto) {
        return texto.length() <= 500 ? texto : texto.substring(0, 499) + "…";
    }
}
