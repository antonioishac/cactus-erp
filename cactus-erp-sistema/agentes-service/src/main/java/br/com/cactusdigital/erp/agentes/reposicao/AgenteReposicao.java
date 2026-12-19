package br.com.cactusdigital.erp.agentes.reposicao;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.AplicadorProposta;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import br.com.cactusdigital.erp.agentes.service.PropostasExistentes;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Resumo semanal de reposição: junta os produtos que acabam antes do prazo (cálculo do próprio estoque, a partir do
 * ledger) num único alerta com o que comprar, o mais urgente primeiro. Não cria pedido: a decisão de compra é do gestor.
 * O modelo apenas escreve a justificativa de prioridade; a lista e as quantidades vêm do estoque.
 */
@Component
public class AgenteReposicao implements Agente, AplicadorProposta {

    public static final String CODIGO = "REPOSICAO_ESTOQUE";
    public static final String TIPO = "REPOSICAO_ESTOQUE";

    private static final Logger log = LoggerFactory.getLogger(AgenteReposicao.class);
    private static final int NO_TEXTO = 8;
    private static final BigDecimal CONFIANCA = new BigDecimal("0.85");

    private final EstoqueClient estoque;
    private final PropostasExistentes propostas;

    public AgenteReposicao(EstoqueClient estoque, PropostasExistentes propostas) {
        this.estoque = estoque;
        this.propostas = propostas;
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Reposição de estoque";
    }

    @Override
    public String descricao() {
        return "Todo começo de semana lista os produtos que vão acabar antes de a reposição chegar, com quanto comprar. "
                + "Só informa: não cria pedido de compra.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        Long empresaId = contexto.empresaId();
        List<EstoqueClient.Sugestao> sugestoes = estoque.reposicao(empresaId);
        if (sugestoes == null || sugestoes.isEmpty()) {
            return new ResultadoAgente(List.of(), 0, "Nenhum produto em risco de ruptura.");
        }
        long semana = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay();
        if (propostas.jaPropos(empresaId, TIPO, semana)) {
            return new ResultadoAgente(List.of(), sugestoes.size(), "Reposição já avisada nesta semana.");
        }
        String lista = sugestoes.stream().limit(NO_TEXTO).map(AgenteReposicao::linha).collect(Collectors.joining("\n"));
        String resto = sugestoes.size() > NO_TEXTO ? "\n…e mais " + (sugestoes.size() - NO_TEXTO) + " produto(s)." : "";
        String descricao = "Produtos que acabam antes da reposição (mais urgentes primeiro):\n" + lista + resto
                + "\n" + prioridade(lista, contexto);
        String evidencia = "{\"produtosEmRisco\":%d,\"maisUrgenteId\":%d}".formatted(sugestoes.size(), sugestoes.get(0).produtoId());
        NovaProposta proposta = new NovaProposta(TIPO, "SEMANA", semana, sugestoes.size() + " produto(s) para repor esta semana",
                descricao, "{}", evidencia, CONFIANCA, null);
        return new ResultadoAgente(List.of(proposta), sugestoes.size(), sugestoes.size() + " produto(s) em risco de ruptura.");
    }

    static String linha(EstoqueClient.Sugestao s) {
        String nome = s.produtoNome() != null ? s.produtoNome() : "Produto #" + s.produtoId();
        return "- %s: %s em estoque, cobertura de %s dia(s), comprar %s".formatted(nome, num(s.quantidadeDisponivel()),
                num(s.diasCobertura()), num(s.quantidadeSugerida()));
    }

    private static String num(BigDecimal v) {
        return v == null ? "?" : v.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private String prioridade(String lista, ContextoAgente contexto) {
        String padrao = "Priorize os de menor cobertura: são os que faltam primeiro.";
        try {
            String texto = contexto.modelo().responder(
                    "Você é comprador de varejo. Em UMA frase curta, em português do Brasil, diga por onde começar as compras, "
                            + "usando só os produtos e números da lista. Não invente nada.", lista).texto();
            return texto == null || texto.isBlank() ? padrao : texto.trim();
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para priorizar a reposição; usando o texto padrão: {}", e.getMessage());
            return padrao;
        }
    }

    @Override
    public String tipo() {
        return TIPO;
    }

    @Override
    public void aplicar(AgenteProposta proposta, byte[] anexo, String contentType) {
        // informativo: nada a executar
    }

    @Override
    public void reverter(AgenteProposta proposta) {
        // informativo: nada a desfazer
    }
}
