package br.com.cactusdigital.erp.loja.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/** Clientes do ERP usados no modo canal (Client Credentials, registration {@code erp}). */
@Configuration
public class ErpClientConfig {

    @Bean
    public OAuth2AuthorizedClientManager erpAuthorizedClientManager(
            ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients) {
        return ServiceOAuth2ClientSupport.authorizedClientManager(registrations, clients);
    }

    @Bean
    public RestClient erpCadastroRestClient(OAuth2AuthorizedClientManager erpAuthorizedClientManager,
            @Value("${cactus.clients.cadastro-base-service.base-url}") String baseUrl) {
        return construir(erpAuthorizedClientManager, baseUrl);
    }

    @Bean
    public RestClient erpEstoqueRestClient(OAuth2AuthorizedClientManager erpAuthorizedClientManager,
            @Value("${cactus.clients.controle-estoque-service.base-url}") String baseUrl) {
        return construir(erpAuthorizedClientManager, baseUrl);
    }

    @Bean
    public RestClient erpFinanceiroRestClient(OAuth2AuthorizedClientManager erpAuthorizedClientManager,
            @Value("${cactus.clients.financeiro-service.base-url}") String baseUrl) {
        return construir(erpAuthorizedClientManager, baseUrl);
    }

    @Bean
    public RestClient erpVendasRestClient(OAuth2AuthorizedClientManager erpAuthorizedClientManager,
            @Value("${cactus.clients.vendas-service.base-url}") String baseUrl) {
        return construir(erpAuthorizedClientManager, baseUrl);
    }

    private RestClient construir(OAuth2AuthorizedClientManager manager, String baseUrl) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        fabrica.setReadTimeout(Duration.ofSeconds(20));
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder().requestFactory(fabrica), manager, "erp")
                .baseUrl(baseUrl)
                .build();
    }
}
