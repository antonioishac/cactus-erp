package br.com.cactusdigital.erp.agentes.conciliacao;

import br.com.cactusdigital.erp.agentes.llm.JsonDoModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Único ponto em que o modelo entra na conciliação: escolher entre DUAS opções que as regras deixaram empatadas e
 * explicar. LGPD: o prompt leva só características numéricas (dias de diferença, % de semelhança, se há documento em
 * comum); nunca nome, histórico bancário, CPF/CNPJ, conta ou valor. Resposta inválida = sem opinião (vale a regra).
 */
@Component
public class DesempateModelo {

    private static final Logger log = LoggerFactory.getLogger(DesempateModelo.class);
    private static final String SISTEMA = "Você ajuda a conciliar extrato bancário. Duas opções de lançamento têm o mesmo valor "
            + "e estão empatadas pelas regras. Escolha a mais provável usando só as características informadas e responda "
            + "SOMENTE com JSON: {\"escolha\":\"A\" ou \"B\",\"justificativa\":\"até 150 caracteres em português\"}.";

    /** @param alternativa true se o modelo preferiu a opção B (a segunda) */
    public record Escolha(boolean alternativa, String justificativa) {
    }

    public Optional<Escolha> decidir(ModeloLinguagem modelo, CombinadorExtrato.Candidato a, CombinadorExtrato.Candidato b) {
        try {
            String texto = modelo.responder(SISTEMA, descrever("A", a) + "\n" + descrever("B", b)).texto();
            Optional<JsonNode> json = JsonDoModelo.extrair(texto);
            if (json.isEmpty()) {
                return Optional.empty();
            }
            String escolha = json.get().path("escolha").asString("").trim().toUpperCase();
            if (!escolha.equals("A") && !escolha.equals("B")) {
                return Optional.empty();
            }
            String justificativa = json.get().path("justificativa").asString("").trim();
            if (justificativa.length() > 200) {
                justificativa = justificativa.substring(0, 199) + "…";
            }
            return Optional.of(new Escolha(escolha.equals("B"), justificativa));
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para desempatar a conciliação; vale a regra: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static String descrever(String letra, CombinadorExtrato.Candidato c) {
        return "Opção %s: diferença de data %d dia(s); semelhança de descrição %d%%; número de documento em comum: %s."
                .formatted(letra, c.diasDiferenca(), Math.round(c.semelhancaTexto() * 100), c.documentoEmComum() ? "sim" : "não");
    }
}
