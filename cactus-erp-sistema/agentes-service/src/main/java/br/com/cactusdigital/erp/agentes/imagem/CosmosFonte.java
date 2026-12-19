package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import br.com.cactusdigital.erp.agentes.config.AgentesProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Cosmos/Bluesoft: catálogo brasileiro por GTIN (API contratada). Desligada sem token. */
@Component
public class CosmosFonte implements FonteImagem {

    private static final Logger log = LoggerFactory.getLogger(CosmosFonte.class);

    private final AgentesProperties propriedades;
    private final RestClient http;

    public CosmosFonte(AgentesProperties propriedades) {
        this.propriedades = propriedades;
        this.http = RestClient.builder().requestFactory(ClientesHttp.comTimeouts()).baseUrl(propriedades.imagens().cosmosUrl())
                .defaultHeader("User-Agent", propriedades.imagens().userAgent())
                .defaultHeader("X-Cosmos-Token", propriedades.imagens().cosmosToken() == null ? "" : propriedades.imagens().cosmosToken())
                .build();
    }

    @Override
    public String nome() {
        return "COSMOS";
    }

    @Override
    public List<CandidataImagem> buscar(ProdutoCadastro produto) {
        if (!propriedades.imagens().cosmosAtivo() || !Gtin.valido(produto.gtin())) {
            return List.of();
        }
        try {
            JsonNode raiz = http.get().uri("/gtins/{g}.json", produto.gtin().trim()).retrieve().body(JsonNode.class);
            String url = raiz == null ? "" : raiz.path("thumbnail").asString("");
            if (url.isBlank()) {
                return List.of();
            }
            return List.of(new CandidataImagem("COSMOS", "Cosmos Bluesoft (termos do contrato)", url,
                    raiz.path("description").asString(""), raiz.path("brand").path("name").asString(""),
                    "https://cosmos.bluesoft.com.br/produtos/" + produto.gtin().trim(), true));
        } catch (RuntimeException e) {
            log.info("Cosmos indisponível para o produto {}: {}", produto.id(), e.getMessage());
            return List.of();
        }
    }
}
