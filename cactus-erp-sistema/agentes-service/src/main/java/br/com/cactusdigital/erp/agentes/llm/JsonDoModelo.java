package br.com.cactusdigital.erp.agentes.llm;

import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modelos pequenos às vezes cercam o JSON com texto ou com ```json. Extrai o primeiro objeto JSON da resposta;
 * se não houver um válido, devolve vazio e o agente trata como "sem opinião" (nunca como aprovação).
 */
public final class JsonDoModelo {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private JsonDoModelo() {
    }

    public static Optional<JsonNode> extrair(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        int inicio = texto.indexOf('{');
        int fim = texto.lastIndexOf('}');
        if (inicio < 0 || fim <= inicio) {
            return Optional.empty();
        }
        try {
            JsonNode no = MAPPER.readTree(texto.substring(inicio, fim + 1));
            return no != null && no.isObject() ? Optional.of(no) : Optional.empty();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
