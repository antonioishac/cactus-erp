package br.com.cactusdigital.erp.loja.frete;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cotação de frete real via Melhor Envio ({@code POST /api/v2/me/shipment/calculate}).
 *
 * <p><b>Limitação conhecida:</b> escrito contra a documentação pública do Melhor Envio e testado SOMENTE contra
 * mock ({@code MockRestServiceServer}) — não houve credenciais nem acesso à API real. Valide em sandbox
 * ({@code base-url=https://sandbox.melhorenvio.com.br}) antes de ligar em produção.
 *
 * <p>Desligado por padrão; ligue com {@code cactus.loja.frete.melhor-envio.enabled=true} e selecione-o com
 * {@code cactus.loja.frete.provedor=MELHOR_ENVIO}. O token vem de propriedade/variável de ambiente, nunca de arquivo.
 * A cotação é por volumes ({@link AgrupadorVolumes}): cada volume vai como um item do payload, com peso real, dimensões
 * e valor declarado. Rede, 5xx e 429 têm retry com backoff exponencial ({@code max-tentativas}, {@code backoff-ms});
 * timeouts configuráveis ({@code connect-timeout-ms}, {@code read-timeout-ms}). Falha de rede/HTTP/parse vira {@link LojaVirtualErrorCode#FRETE_PROVEDOR_INDISPONIVEL} (502).
 */
@Component
@ConditionalOnProperty(name = "cactus.loja.frete.melhor-envio.enabled", havingValue = "true")
public class MelhorEnvioProvedorFrete implements ProvedorFrete {

    public static final String NOME = "MELHOR_ENVIO";
    private static final Logger log = LoggerFactory.getLogger(MelhorEnvioProvedorFrete.class);
    private static final String PATH_COTACAO = "/api/v2/me/shipment/calculate";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient restClient;
    private final String cepOrigem;
    private final int maxTentativas;
    private final long backoffMs;

    @Autowired
    public MelhorEnvioProvedorFrete(
            RestClient.Builder builder,
            @Value("${cactus.loja.frete.melhor-envio.base-url:https://melhorenvio.com.br}") String baseUrl,
            @Value("${cactus.loja.frete.melhor-envio.token:}") String token,
            @Value("${cactus.loja.frete.melhor-envio.cep-origem:}") String cepOrigem,
            @Value("${cactus.loja.frete.melhor-envio.user-agent:CactusERP-LojaVirtual}") String userAgent,
            @Value("${cactus.loja.frete.melhor-envio.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${cactus.loja.frete.melhor-envio.read-timeout-ms:6000}") long readTimeoutMs,
            @Value("${cactus.loja.frete.melhor-envio.max-tentativas:3}") int maxTentativas,
            @Value("${cactus.loja.frete.melhor-envio.backoff-ms:300}") long backoffMs) {
        this(comTimeouts(builder, connectTimeoutMs, readTimeoutMs), baseUrl, token, cepOrigem, userAgent, maxTentativas, backoffMs);
    }

    /** Usado nos testes: o builder já vem com a factory do mock, que não pode ser sobrescrita. */
    MelhorEnvioProvedorFrete(RestClient.Builder builder, String baseUrl, String token, String cepOrigem,
            String userAgent, int maxTentativas, long backoffMs) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.cepOrigem = somenteDigitos(cepOrigem);
        this.maxTentativas = Math.max(1, maxTentativas);
        this.backoffMs = Math.max(0, backoffMs);
    }

    private static RestClient.Builder comTimeouts(RestClient.Builder builder, long connectMs, long readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectMs));
        factory.setReadTimeout(Duration.ofMillis(readMs));
        return builder.requestFactory(factory);
    }

    @Override
    public String nome() {
        return NOME;
    }

    /** Sem dimensões: uma caixa mínima com o peso informado (o fluxo normal usa {@link #cotarVolumes}). */
    @Override
    public List<OpcaoFrete> cotar(String cepDestino, BigDecimal pesoKgTotal, BigDecimal valorDeclarado) {
        return cotarVolumes(cepDestino, List.of(new VolumeFrete(pesoKgTotal, 20, 15, 10, valorDeclarado)));
    }

    @Override
    public List<OpcaoFrete> cotarVolumes(String cepDestino, List<VolumeFrete> volumes) {
        Map<String, Object> corpo = montarRequisicao(cepDestino, volumes);
        for (int tentativa = 1; ; tentativa++) {
            try {
                String resposta = restClient.post()
                        .uri(PATH_COTACAO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(corpo)
                        .retrieve()
                        .body(String.class);
                return interpretar(resposta);
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                // Não loga corpo/headers (token). Só a classe e a mensagem da falha.
                log.warn("Falha ao cotar frete no Melhor Envio (tentativa {}/{}): {}: {}", tentativa, maxTentativas,
                        e.getClass().getSimpleName(), e.getMessage());
                if (tentativa >= maxTentativas || !transitoria(e)) {
                    throw new BusinessException(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL);
                }
                esperar(backoffMs << (tentativa - 1));
            }
        }
    }

    /** Rede, 5xx e 429 valem nova tentativa; demais 4xx (token, payload) e respostas ilegíveis não. */
    private static boolean transitoria(Exception e) {
        if (e instanceof ResourceAccessException || e instanceof HttpServerErrorException) {
            return true;
        }
        return e instanceof HttpClientErrorException c && c.getStatusCode().value() == 429;
    }

    private static void esperar(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private Map<String, Object> montarRequisicao(String cepDestino, List<VolumeFrete> volumes) {
        List<Map<String, Object>> produtos = new ArrayList<>();
        int i = 1;
        for (VolumeFrete v : volumes) {
            Map<String, Object> produto = new LinkedHashMap<>();
            produto.put("id", String.valueOf(i++));
            produto.put("width", v.larguraCm());
            produto.put("height", v.alturaCm());
            produto.put("length", v.comprimentoCm());
            produto.put("weight", v.pesoKg().setScale(3, RoundingMode.HALF_UP));
            produto.put("insurance_value", v.valorDeclarado().setScale(2, RoundingMode.HALF_UP));
            produto.put("quantity", 1);
            produtos.add(produto);
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("from", Map.of("postal_code", cepOrigem));
        corpo.put("to", Map.of("postal_code", somenteDigitos(cepDestino)));
        corpo.put("products", produtos);
        corpo.put("options", Map.of("receipt", false, "own_hand", false));
        return corpo;
    }

    private List<OpcaoFrete> interpretar(String json) {
        JsonNode raiz = JSON.readTree(json == null ? "[]" : json);
        if (!raiz.isArray()) {
            throw new BusinessException(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL);
        }
        List<OpcaoFrete> opcoes = new ArrayList<>();
        for (JsonNode s : raiz) {
            if (s.hasNonNull("error")) {
                continue;
            }
            JsonNode preco = s.hasNonNull("custom_price") ? s.get("custom_price") : s.path("price");
            JsonNode prazo = s.hasNonNull("custom_delivery_time") ? s.get("custom_delivery_time") : s.path("delivery_time");
            if (!s.hasNonNull("id") || preco.isMissingNode() || preco.isNull() || prazo.isMissingNode() || prazo.isNull()) {
                continue;
            }
            String empresa = s.path("company").path("name").asString("");
            String servico = s.path("name").asString("");
            String nome = empresa.isBlank() ? servico : empresa + " - " + servico;
            opcoes.add(new OpcaoFrete("ME_" + s.get("id").asString(), nome,
                    new BigDecimal(preco.asString()).setScale(2, RoundingMode.HALF_UP),
                    Integer.parseInt(prazo.asString())));
        }
        return opcoes;
    }

    private static String somenteDigitos(String cep) {
        return cep == null ? "" : cep.replaceAll("\\D", "");
    }
}
