package br.com.cactusdigital.erp.agentes.copiloto;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.service.ConfiguracaoAgentesService;
import br.com.cactusdigital.erp.agentes.service.ConsumoService;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** "Pergunte ao estoque": o modelo escolhe entre consultas fixas; sem IA (ou sem limite de tokens) valem as regras. */
@Slf4j
@Service
public class PerguntaEstoqueService {

    public static final String CODIGO = "PERGUNTE_ESTOQUE";

    static final String SISTEMA = """
            Você responde perguntas sobre o estoque da empresa no Cactus ERP, em português do Brasil, de forma curta.
            Use SOMENTE os dados devolvidos pelas ferramentas; nunca invente números ou produtos.
            Se as ferramentas não respondem à pergunta, diga o que dá para consultar: saldo e disponível, mais vendidos,
            ponto de pedido e vencimentos. Você só consulta, não altera nada. Hoje é %s.""";

    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final AgenteExecucaoRepository execucoes;
    private final EscopoUsuario escopo;
    private final String estoqueUrl;
    private final String cadastroUrl;
    private final String biUrl;

    public PerguntaEstoqueService(ConfiguracaoAgentesService configuracao, ConsumoService consumo, ModeloRouter roteador,
            AgenteExecucaoRepository execucoes, EscopoUsuario escopo,
            @Value("${cactus.clients.controle-estoque-service.base-url}") String estoqueUrl,
            @Value("${cactus.clients.cadastro-base-service.base-url}") String cadastroUrl,
            @Value("${cactus.clients.business-intelligence-service.base-url}") String biUrl) {
        this.configuracao = configuracao;
        this.consumo = consumo;
        this.roteador = roteador;
        this.execucoes = execucoes;
        this.escopo = escopo;
        this.estoqueUrl = estoqueUrl;
        this.cadastroUrl = cadastroUrl;
        this.biUrl = biUrl;
    }

    /** {@code aviso} preenchido = respondido pelas regras, sem IA. */
    public record Resposta(String resposta, List<String> ferramentasUsadas, long tokensEntrada, long tokensSaida, String aviso) {
    }

    public Resposta perguntar(String pergunta) {
        if (pergunta == null || pergunta.isBlank() || pergunta.length() > 300) {
            throw new BusinessException(AgentesErrorCode.PERGUNTA_INVALIDA);
        }
        Long empresaId = escopo.empresaId();
        AgenteEmpresa empresa = configuracao.empresa(empresaId);
        if (!empresa.isIaHabilitada()) {
            return porRegras(pergunta, empresaId, "A IA está desligada para esta empresa.");
        }
        if (empresa.getLimiteMensalTokens() != null && consumo.tokensNoMes(empresaId) >= empresa.getLimiteMensalTokens()) {
            return porRegras(pergunta, empresaId, "O limite mensal de IA foi atingido.");
        }
        FerramentasEstoque ferramentas = ferramentas(empresaId);
        AgenteExecucao execucao = execucoes.save(AgenteExecucao.builder().empresaId(empresaId).agente(CODIGO)
                .origem(OrigemExecucao.MANUAL).perfilModelo(empresa.getPerfilPadrao()).situacao(SituacaoExecucao.EXECUTANDO)
                .inicio(Instant.now()).build());
        try {
            RespostaModelo resposta = roteador.para(empresaId, empresa.getPerfilPadrao())
                    .conversarComFerramentas(SISTEMA.formatted(LocalDate.now()), pergunta.trim(), ferramentas);
            execucao.setSituacao(SituacaoExecucao.CONCLUIDA);
            execucao.setTokensEntrada(resposta.tokensEntrada());
            execucao.setTokensSaida(resposta.tokensSaida());
            return new Resposta(resposta.texto().trim(), ferramentas.usadas(), resposta.tokensEntrada(),
                    resposta.tokensSaida(), null);
        } catch (RuntimeException e) {
            log.warn("Pergunte ao estoque sem modelo (empresa {}): {}", empresaId, e.getMessage());
            execucao.setSituacao(SituacaoExecucao.FALHOU);
            execucao.setErro(e.getClass().getSimpleName());
            return porRegras(pergunta, empresaId, "O modelo de IA não está disponível.");
        } finally {
            execucao.setFim(Instant.now());
            execucoes.save(execucao);
        }
    }

    private Resposta porRegras(String pergunta, Long empresaId, String motivo) {
        FerramentasEstoque ferramentas = ferramentas(empresaId);
        String texto = RegrasPerguntaEstoque.responder(pergunta.trim(), ferramentas);
        return new Resposta(texto, ferramentas.usadas(), 0, 0, motivo + " Resposta por regras.");
    }

    private FerramentasEstoque ferramentas(Long empresaId) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth != null && auth.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
        }
        return new FerramentasEstoque(cliente(estoqueUrl, jwt), cliente(cadastroUrl, jwt), cliente(biUrl, jwt), empresaId);
    }

    private static RestClient cliente(String url, Jwt jwt) {
        return RestClient.builder().baseUrl(url).defaultHeader("Authorization", "Bearer " + jwt.getTokenValue()).build();
    }
}
