package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.byok.ValidadorUrlProvedor;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.common.net.DestinoExterno;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link ModeloLinguagem} para qualquer API compatível com o {@code /chat/completions} da OpenAI, com a chave da empresa.
 * A URL é revalidada contra SSRF a cada chamada e a conexão vai direto ao IP validado (sem DNS rebinding, sem
 * redirecionamento). A chave só trafega no cabeçalho {@code Authorization}; mensagens de erro nunca a carregam.
 * Não oferece chamada de ferramentas (o Pergunte ao ERP precisa de um modelo da Anthropic ou local).
 */
public class OpenAiCompativelModelo implements ModeloLinguagem {

    private static final long LIMITE_CORPO = 2L * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ValidadorUrlProvedor validador;
    private final HttpsFixoNoIp.Transporte transporte;
    private final String urlBase;
    private final String chave;
    private final String modelo;
    private final int maxTokens;

    public OpenAiCompativelModelo(ValidadorUrlProvedor validador, HttpsFixoNoIp.Transporte transporte, String urlBase,
            String chave, String modelo, int maxTokens) {
        this.validador = validador;
        this.transporte = transporte;
        this.urlBase = urlBase;
        this.chave = chave;
        this.modelo = modelo;
        this.maxTokens = maxTokens;
    }

    @Override
    public PerfilModelo perfil() {
        return PerfilModelo.NUVEM;
    }

    @Override
    public RespostaModelo responder(String sistema, String usuario) {
        return chamar(sistema, usuario);
    }

    @Override
    public RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType) {
        String dataUri = "data:" + contentType + ";base64," + Base64.getEncoder().encodeToString(imagem);
        return chamar(sistema, List.of(
                Map.of("type", "text", "text", usuario),
                Map.of("type", "image_url", "image_url", Map.of("url", dataUri))));
    }

    private RespostaModelo chamar(String sistema, Object conteudoUsuario) {
        DestinoExterno.Validado destino = validador.validar(urlBase);
        String caminho = destino.caminhoEQuery().replaceAll("/+$", "") + "/chat/completions";
        Map<String, Object> corpo = Map.of(
                "model", modelo,
                "temperature", 0.1,
                "max_tokens", maxTokens,
                "messages", List.of(
                        Map.of("role", "system", "content", sistema),
                        Map.of("role", "user", "content", conteudoUsuario)));
        try {
            HttpsFixoNoIp.Resposta resposta = HttpsFixoNoIp.postarJson(transporte, destino.host(), destino.porta(), caminho,
                    destino.ip(), TIMEOUT, LIMITE_CORPO, Map.of("Authorization", "Bearer " + chave),
                    JSON.writeValueAsBytes(corpo));
            if (resposta.excedeuLimite()) {
                throw new IllegalStateException("Resposta do provedor grande demais");
            }
            if (resposta.status() != 200) {
                throw new IllegalStateException("O provedor respondeu HTTP " + resposta.status());
            }
            return converter(JSON.readTree(new String(resposta.corpo(), StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new IllegalStateException("Falha de comunicação com o provedor de IA");
        }
    }

    private static RespostaModelo converter(JsonNode raiz) {
        String texto = raiz.path("choices").path(0).path("message").path("content").asString("");
        JsonNode uso = raiz.path("usage");
        return new RespostaModelo(texto, uso.path("prompt_tokens").asLong(0), uso.path("completion_tokens").asLong(0));
    }
}
