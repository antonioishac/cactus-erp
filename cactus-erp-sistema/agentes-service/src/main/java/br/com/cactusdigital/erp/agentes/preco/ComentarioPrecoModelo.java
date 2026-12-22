package br.com.cactusdigital.erp.agentes.preco;

import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Único ponto em que o modelo entra no agente de preço: escrever UMA frase de contexto para quem vai decidir. Não
 * escolhe preço (já vem da regra). Privacidade: o prompt leva só tipo e percentuais — sem nome do produto, fornecedor,
 * valores em reais ou quantidades. Falha ou resposta vazia = sem comentário (a justificativa da regra basta).
 */
@Component
public class ComentarioPrecoModelo {

    private static final Logger log = LoggerFactory.getLogger(ComentarioPrecoModelo.class);
    private static final String SISTEMA = "Você é analista de preços de varejo. Uma regra já calculou o novo preço. Escreva UMA frase "
            + "curta em português (até 200 caracteres) apontando o principal risco ou cuidado ao aplicar esse ajuste "
            + "(ex.: concorrência, elasticidade, comunicar a equipe). Não proponha outro preço. Responda só a frase.";

    public Optional<String> comentar(ModeloLinguagem modelo, PrecificadorMargem.Sugestao s) {
        try {
            String texto = modelo.responder(SISTEMA, descrever(s)).texto();
            if (texto == null || texto.isBlank()) {
                return Optional.empty();
            }
            String limpo = texto.strip().replaceAll("\\s+", " ");
            return Optional.of(limpo.length() > 280 ? limpo.substring(0, 279) + "…" : limpo);
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para comentar a sugestão de preço; vale a justificativa da regra: {}", e.getMessage());
            return Optional.empty();
        }
    }

    static String descrever(PrecificadorMargem.Sugestao s) {
        BigDecimal variacao = s.precoSugerido().subtract(s.precoAtual()).divide(s.precoAtual(), 4, RoundingMode.HALF_UP);
        return "Tipo do ajuste: %s. Variação de preço: %s%%. Margem atual: %s%%; margem após o ajuste: %s%%."
                .formatted(s.motivo(), pct(variacao), pct(s.margemAtual()), pct(s.margemSugerida()));
    }

    private static String pct(BigDecimal f) {
        return f.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }
}
