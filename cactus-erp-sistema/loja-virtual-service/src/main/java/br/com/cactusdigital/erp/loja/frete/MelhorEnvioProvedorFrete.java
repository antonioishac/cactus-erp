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
 * As variantes não têm dimensões, então a cotação usa uma única caixa com as dimensões padrão configuradas e o peso
 * total do carrinho. Falha de rede/HTTP/parse vira {@link LojaVirtualErrorCode#FRETE_PROVEDOR_INDISPONIVEL} (502).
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
    private final int altura;
    private final int largura;
    private final int comprimento;

    @Autowired
    public MelhorEnvioProvedorFrete(
            RestClient.Builder builder,
            @Value("${cactus.loja.frete.melhor-envio.base-url:https://melhorenvio.com.br}") String baseUrl,
            @Value("${cactus.loja.frete.melhor-envio.token:}") String token,
            @Value("${cactus.loja.frete.melhor-envio.cep-origem:}") String cepOrigem,
            @Value("${cactus.loja.frete.melhor-envio.user-agent:CactusERP-LojaVirtual}") String userAgent,
            @Value("${cactus.loja.frete.melhor-envio.altura-cm:10}") int altura,
            @Value("${cactus.loja.frete.melhor-envio.largura-cm:15}") int largura,
            @Value("${cactus.loja.frete.melhor-envio.comprimento-cm:20}") int comprimento) {
        this(comTimeouts(builder), baseUrl, token, cepOrigem, userAgent, altura, largura, comprimento, true);
    }

    /** Usado nos testes: o builder já vem com a factory do mock, que não pode ser sobrescrita. */
    MelhorEnvioProvedorFrete(RestClient.Builder builder, String baseUrl, String token, String cepOrigem,
            String userAgent, int altura, int largura, int comprimento, boolean ignorado) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.cepOrigem = somenteDigitos(cepOrigem);
        this.altura = altura;
        this.largura = largura;
        this.comprimento = comprimento;
    }

    private static RestClient.Builder comTimeouts(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(8));
        return builder.requestFactory(factory);
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public List<OpcaoFrete> cotar(String cepDestino, BigDecimal pesoKgTotal, BigDecimal valorDeclarado) {
        try {
            String resposta = restClient.post()
                    .uri(PATH_COTACAO)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(montarRequisicao(cepDestino, pesoKgTotal, valorDeclarado))
                    .retrieve()
                    .body(String.class);
            return interpretar(resposta);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // Não loga corpo/headers (token). Só a classe e a mensagem da falha.
            log.warn("Falha ao cotar frete no Melhor Envio: {}: {}", e.getClass().getSimpleName(), e.getMessage());
            throw new BusinessException(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL);
        }
    }

    private Map<String, Object> montarRequisicao(String cepDestino, BigDecimal peso, BigDecimal valor) {
        Map<String, Object> produto = new LinkedHashMap<>();
        produto.put("id", "1");
        produto.put("width", largura);
        produto.put("height", altura);
        produto.put("length", comprimento);
        produto.put("weight", peso.setScale(3, RoundingMode.HALF_UP));
        produto.put("insurance_value", valor.setScale(2, RoundingMode.HALF_UP));
        produto.put("quantity", 1);

        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("from", Map.of("postal_code", cepOrigem));
        corpo.put("to", Map.of("postal_code", somenteDigitos(cepDestino)));
        corpo.put("products", List.of(produto));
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
