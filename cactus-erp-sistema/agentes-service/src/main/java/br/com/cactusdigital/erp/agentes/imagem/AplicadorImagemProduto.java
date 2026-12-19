package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.agente.AplicadorProposta;
import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publica a foto aprovada pelas APIs do cadastro-base (upload + anexar à galeria). O produto é carimbado lá, então o
 * pull incremental do PDV e da loja enxerga a mudança como qualquer edição manual. Desfazer remove a foto da galeria.
 */
@Component
public class AplicadorImagemProduto implements AplicadorProposta {

    private final CadastroBaseClient cadastro;
    private final JsonMapper json = JsonMapper.builder().build();

    public AplicadorImagemProduto(CadastroBaseClient cadastro) {
        this.cadastro = cadastro;
    }

    @Override
    public String tipo() {
        return AgenteImagensProduto.TIPO_PROPOSTA;
    }

    @Override
    public void aplicar(AgenteProposta proposta, byte[] anexo, String contentType) {
        if (anexo == null || anexo.length == 0) {
            throw new IllegalStateException("A proposta não tem a foto guardada");
        }
        JsonNode dados = json.readTree(proposta.getPayload());
        Long produtoId = dados.path("produtoId").asLong();
        String hash = dados.path("hash").asString("");
        String url = cadastro.enviarFoto(anexo);
        cadastro.anexarImagem(produtoId, url, hash);
        Map<String, Object> novo = new LinkedHashMap<>();
        dados.properties().forEach(e -> novo.put(e.getKey(), e.getValue()));
        novo.put("urlAplicada", url);
        proposta.setPayload(json.writeValueAsString(novo));
    }

    @Override
    public void reverter(AgenteProposta proposta) {
        JsonNode dados = json.readTree(proposta.getPayload());
        String url = dados.path("urlAplicada").asString("");
        if (url.isBlank()) {
            throw new IllegalStateException("A proposta não registra a URL aplicada");
        }
        cadastro.removerImagem(dados.path("produtoId").asLong(), url);
    }
}
