package br.com.cactusdigital.erp.agentes.anomalia;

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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Vigia o faturamento: dias da última semana que fogem do padrão dos 30 dias anteriores viram um alerta com a causa a
 * investigar. É só informativo (a proposta não altera nada): o gestor "dispensa" depois de ver. A detecção é estatística
 * ({@link DetectorAnomalias}); o modelo apenas redige o texto, e se ele falhar o alerta sai com a explicação padrão.
 */
@Component
public class AgenteAnomaliasFaturamento implements Agente, AplicadorProposta {

    public static final String CODIGO = "ANOMALIAS_FATURAMENTO";
    public static final String TIPO = "ANOMALIA_FATURAMENTO";

    private static final Logger log = LoggerFactory.getLogger(AgenteAnomaliasFaturamento.class);
    private static final int DIAS_BASE = 30;
    private static final int DIAS_JANELA = 7;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));

    private final BiClient bi;
    private final PropostasExistentes propostas;

    public AgenteAnomaliasFaturamento(BiClient bi, PropostasExistentes propostas) {
        this.bi = bi;
        this.propostas = propostas;
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Anomalias de faturamento";
    }

    @Override
    public String descricao() {
        return "Avisa quando um dia da última semana vendeu muito acima ou abaixo do padrão dos 30 dias anteriores, "
                + "com a causa provável a investigar. Só informa: não altera nenhum cadastro.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        LocalDate ontem = LocalDate.now().minusDays(1);
        LocalDate inicioBase = ontem.minusDays(DIAS_BASE + DIAS_JANELA - 1L);
        BiClient.Faturamento faturamento = bi.faturamento(contexto.empresaId(), inicioBase, ontem);
        Map<LocalDate, BigDecimal> porDia = new HashMap<>();
        if (faturamento != null && faturamento.dias() != null) {
            for (BiClient.Dia d : faturamento.dias()) {
                if (d.dataReferencia() != null && d.valorLiquido() != null) {
                    porDia.merge(d.dataReferencia(), d.valorLiquido(), BigDecimal::add);
                }
            }
        }
        // dia sem registro vale zero: a loja que sempre vende e um dia não vendeu nada é justamente o caso a avisar
        Map<LocalDate, BigDecimal> completo = new HashMap<>();
        for (LocalDate d = inicioBase; !d.isAfter(ontem); d = d.plusDays(1)) {
            completo.put(d, porDia.getOrDefault(d, BigDecimal.ZERO));
        }
        List<LocalDate> janela = new ArrayList<>();
        for (int i = 0; i < DIAS_JANELA; i++) {
            janela.add(ontem.minusDays(i));
        }

        List<NovaProposta> novas = new ArrayList<>();
        for (DetectorAnomalias.Anomalia a : DetectorAnomalias.detectar(completo, janela)) {
            long referencia = a.dia().toEpochDay();
            if (propostas.jaPropos(contexto.empresaId(), TIPO, referencia)) {
                continue;
            }
            novas.add(proposta(a, referencia, contexto));
        }
        return new ResultadoAgente(novas, completo.size(), novas.size() + " dia(s) atípico(s) nos últimos " + DIAS_JANELA + " dias.");
    }

    private NovaProposta proposta(DetectorAnomalias.Anomalia a, long referencia, ContextoAgente contexto) {
        String sentido = a.queda() ? "abaixo" : "acima";
        long pct = Math.abs(Math.round(a.desvioRelativo() * 100));
        String fato = "Faturamento líquido de %s em %s: %d%% %s da média diária de %s dos %d dias anteriores."
                .formatted(MOEDA.format(a.valor()), DATA.format(a.dia()), pct, sentido, MOEDA.format(a.media()), DIAS_BASE);
        String descricao = fato + " " + causaProvavel(a, fato, contexto);
        String evidencia = "{\"dia\":\"%s\",\"valor\":%s,\"mediaBase\":%s,\"z\":%.2f,\"diasBase\":%d}"
                .formatted(a.dia(), a.valor().toPlainString(), a.media().toPlainString(), a.z(), DIAS_BASE);
        String titulo = (a.queda() ? "Queda" : "Pico") + " de faturamento em " + DATA.format(a.dia());
        return new NovaProposta(TIPO, "DIA", referencia, titulo, descricao, "{}", evidencia, a.confianca(), null);
    }

    private String causaProvavel(DetectorAnomalias.Anomalia a, String fato, ContextoAgente contexto) {
        String padrao = a.queda()
                ? "Verifique: PDV/loja fora do ar, feriado ou evento local, falha de sincronização de vendas, ruptura de produtos de maior giro."
                : "Verifique: promoção ou venda grande pontual, lançamento duplicado, evento local; confirme se o estoque aguenta.";
        try {
            String resposta = contexto.modelo().responder(
                    "Você é analista de varejo. Em UMA frase curta, em português do Brasil, diga a causa mais provável a investigar "
                            + "para a variação de faturamento descrita, sem inventar dados e sem usar números novos.",
                    fato).texto();
            return resposta == null || resposta.isBlank() ? padrao : resposta.trim();
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para explicar a anomalia; usando o texto padrão: {}", e.getMessage());
            return padrao;
        }
    }

    // O alerta é só informativo: "aplicar" apenas reconhece a ciência, sem tocar em nenhum serviço.
    @Override
    public String tipo() {
        return TIPO;
    }

    @Override
    public void aplicar(AgenteProposta proposta, byte[] anexo, String contentType) {
        // nada a executar
    }

    @Override
    public void reverter(AgenteProposta proposta) {
        // nada a desfazer
    }
}
