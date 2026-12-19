package br.com.cactusdigital.erp.agentes.caixa;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.AplicadorProposta;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import br.com.cactusdigital.erp.agentes.service.PropostasExistentes;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Avisa com antecedência que o caixa pode ficar negativo: saldo de hoje + vencimentos em aberto dos próximos 45 dias. A
 * conta é determinística ({@link ProjetorCaixa}); o modelo só sugere as opções em linguagem simples. Informativo, no máximo
 * um aviso por semana. Limite conhecido: o fluxo só enxerga títulos já lançados (venda futura e despesa sem título não entram).
 */
@Component
public class AgenteRiscoCaixa implements Agente, AplicadorProposta {

    public static final String CODIGO = "RISCO_CAIXA";
    public static final String TIPO = "RISCO_CAIXA";

    private static final Logger log = LoggerFactory.getLogger(AgenteRiscoCaixa.class);
    private static final int HORIZONTE_DIAS = 45;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
    /** Projeção só com títulos lançados: confiança moderada de propósito. */
    private static final BigDecimal CONFIANCA = new BigDecimal("0.75");

    private final FinanceiroClient financeiro;
    private final PropostasExistentes propostas;

    public AgenteRiscoCaixa(FinanceiroClient financeiro, PropostasExistentes propostas) {
        this.financeiro = financeiro;
        this.propostas = propostas;
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Risco de caixa";
    }

    @Override
    public String descricao() {
        return "Projeta o saldo dos próximos 45 dias (saldo atual + contas a receber e a pagar em aberto) e avisa antes de o caixa "
                + "ficar negativo, com as opções para evitar. Só informa: não move dinheiro nem altera títulos.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        Long empresaId = contexto.empresaId();
        LocalDate hoje = LocalDate.now();
        FinanceiroClient.PosicaoCaixa posicao = financeiro.posicaoCaixa(empresaId);
        List<FinanceiroClient.PeriodoFluxo> fluxo = financeiro.fluxoDiario(empresaId, hoje, hoje.plusDays(HORIZONTE_DIAS));
        BigDecimal saldo = posicao != null && posicao.saldoGeral() != null ? posicao.saldoGeral() : BigDecimal.ZERO;
        var risco = ProjetorCaixa.avaliar(saldo, fluxo == null ? List.of() : fluxo);
        if (risco.isEmpty()) {
            return new ResultadoAgente(List.of(), 1, "Caixa sem risco de ficar negativo em " + HORIZONTE_DIAS + " dias.");
        }
        long semana = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay();
        if (propostas.jaPropos(empresaId, TIPO, semana)) {
            return new ResultadoAgente(List.of(), 1, "Risco de caixa já avisado nesta semana.");
        }
        ProjetorCaixa.Risco r = risco.get();
        String fato = ("Com o saldo de hoje de %s e os títulos em aberto, o caixa deve ficar negativo a partir de %s (%s), "
                + "chegando ao pior ponto de %s em %s.")
                .formatted(MOEDA.format(r.saldoInicial()), DATA.format(r.primeiroDiaNegativo()), MOEDA.format(r.saldoNesseDia()),
                        MOEDA.format(r.piorSaldo()), DATA.format(r.piorDia()));
        String evidencia = "{\"saldoInicial\":%s,\"primeiroDiaNegativo\":\"%s\",\"piorDia\":\"%s\",\"piorSaldo\":%s,\"horizonteDias\":%d}"
                .formatted(r.saldoInicial().toPlainString(), r.primeiroDiaNegativo(), r.piorDia(), r.piorSaldo().toPlainString(), HORIZONTE_DIAS);
        NovaProposta proposta = new NovaProposta(TIPO, "SEMANA", semana, "Caixa pode faltar em " + DATA.format(r.primeiroDiaNegativo()),
                fato + " " + opcoes(fato, contexto), "{}", evidencia, CONFIANCA, null);
        return new ResultadoAgente(List.of(proposta), 1, "Risco de caixa a partir de " + DATA.format(r.primeiroDiaNegativo()) + ".");
    }

    private String opcoes(String fato, ContextoAgente contexto) {
        String padrao = "Opções: antecipar recebíveis (cobrar quem vence antes, descontar duplicatas), negociar prazo com fornecedores "
                + "dos maiores vencimentos, ou reforçar o caixa antes da data.";
        try {
            String resposta = contexto.modelo().responder(
                    "Você é consultor financeiro de varejo. Em até duas frases curtas, em português do Brasil, sugira as ações mais "
                            + "práticas para evitar o caixa negativo descrito. Não invente valores nem datas.", fato).texto();
            return resposta == null || resposta.isBlank() ? padrao : resposta.trim();
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para sugerir opções de caixa; usando o texto padrão: {}", e.getMessage());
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
