package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import br.com.cactusdigital.erp.agentes.config.AgentesProperties;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Open Food Facts: base aberta (ODbL; fotos CC-BY-SA) com busca por GTIN e por nome. Boa para alimentos/bebidas/higiene
 * e a mais segura do ponto de vista de direitos de imagem.
 */
@Component
public class OpenFoodFactsFonte implements FonteImagem {

    private static final Logger log = LoggerFactory.getLogger(OpenFoodFactsFonte.class);
    static final String LICENCA = "CC-BY-SA 3.0 (Open Food Facts)";

    private final RestClient http;

    @org.springframework.beans.factory.annotation.Autowired
    public OpenFoodFactsFonte(AgentesProperties propriedades) {
        this(RestClient.builder().requestFactory(ClientesHttp.comTimeouts()).baseUrl(propriedades.imagens().openFoodFactsUrl())
                .defaultHeader("User-Agent", propriedades.imagens().userAgent()).build());
    }

    OpenFoodFactsFonte(RestClient http) {
        this.http = http;
    }

    @Override
    public String nome() {
        return "OPEN_FOOD_FACTS";
    }

    @Override
    public List<CandidataImagem> buscar(ProdutoCadastro produto) {
        List<CandidataImagem> candidatas = new ArrayList<>();
        if (Gtin.valido(produto.gtin())) {
            porGtin(produto, candidatas);
        }
        if (candidatas.isEmpty() && produto.nome() != null && !produto.nome().isBlank()) {
            porNome(produto, candidatas);
        }
        return candidatas;
    }

    /** GTIN que a base não conhece responde 404: é "não achei", e a busca por nome ainda deve acontecer. */
    private void porGtin(ProdutoCadastro produto, List<CandidataImagem> candidatas) {
        try {
            JsonNode raiz = http.get().uri("/api/v2/product/{g}.json?fields=code,product_name,brands,image_front_url", produto.gtin().trim())
                    .retrieve().body(JsonNode.class);
            if (raiz != null && raiz.path("status").asInt(0) == 1) {
                adicionar(candidatas, raiz.path("product"), true);
            }
        } catch (HttpClientErrorException.NotFound e) {
            log.debug("GTIN {} não está no Open Food Facts", produto.gtin());
        } catch (RuntimeException e) {
            log.info("Open Food Facts indisponível (GTIN) para o produto {}: {}", produto.id(), resumo(e));
        }
    }

    private void porNome(ProdutoCadastro produto, List<CandidataImagem> candidatas) {
        try {
            JsonNode raiz = http.get().uri(b -> b.path("/cgi/search.pl")
                    .queryParam("search_terms", produto.nome()).queryParam("search_simple", 1).queryParam("json", 1)
                    .queryParam("page_size", 5).queryParam("fields", "code,product_name,brands,image_front_url").build())
                    .retrieve().body(JsonNode.class);
            if (raiz != null) {
                for (JsonNode p : raiz.path("products")) {
                    adicionar(candidatas, p, false);
                }
            }
        } catch (RuntimeException e) {
            log.info("Open Food Facts indisponível (nome) para o produto {}: {}", produto.id(), resumo(e));
        }
    }

    private static String resumo(RuntimeException e) {
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m.substring(0, Math.min(m.length(), 120));
    }

    private static void adicionar(List<CandidataImagem> lista, JsonNode produto, boolean porGtin) {
        String url = produto.path("image_front_url").asString("");
        if (url.isBlank()) {
            return;
        }
        String codigo = produto.path("code").asString("");
        lista.add(new CandidataImagem("OPEN_FOOD_FACTS", LICENCA, url, produto.path("product_name").asString(""),
                produto.path("brands").asString(""), "https://world.openfoodfacts.org/product/" + codigo, porGtin));
    }
}
