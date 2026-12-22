package br.com.cactusdigital.erp.agentes.reposicao;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Leitura dos insights de estoque (reposição) com o token do agentes-service. Só leitura. */
@Component
public class EstoqueClient {

    public record Sugestao(Long produtoId, String produtoNome, BigDecimal quantidadeDisponivel, BigDecimal consumoDiario,
            BigDecimal diasCobertura, BigDecimal quantidadeSugerida, String urgencia) {
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record Parado(Long produtoId, String produtoNome, BigDecimal quantidade, BigDecimal valorImobilizado) {
    }

    private final RestClient http;

    @Autowired
    public EstoqueClient(ClientRegistrationRepository registros, OAuth2AuthorizedClientService servico,
            @Value("${cactus.clients.controle-estoque-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, servico);
        this.http = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "controle-estoque-service")
                .baseUrl(baseUrl).build();
    }

    /** Construtor para testes. */
    public EstoqueClient(RestClient http) {
        this.http = http;
    }

    public List<Sugestao> reposicao(Long empresaId) {
        return http.get().uri("/api/v1/insights/reposicao?empresaId={e}&limite=100", empresaId)
                .retrieve().body(new ParameterizedTypeReference<List<Sugestao>>() { });
    }

    /** Produtos com saldo e sem saída nos últimos {@code dias} (maior valor imobilizado primeiro). */
    public List<Parado> parados(Long empresaId, int dias, int limite) {
        return http.get().uri("/api/v1/insights/estoque-parado?empresaId={e}&dias={d}&limite={l}", empresaId, dias, limite)
                .retrieve().body(new ParameterizedTypeReference<List<Parado>>() { });
    }
}
