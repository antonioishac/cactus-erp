package br.com.cactusdigital.erp.compras.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/** Cliente OAuth2 (Client Credentials) do {@code contabilidade-service} — contabilização automática de compras recebidas. */
@Configuration
public class ContabilidadeClientConfig {

    @Bean
    public RestClient contabilidadeRestClient(
            ClientRegistrationRepository clientRegistrationRepository, OAuth2AuthorizedClientService authorizedClientService,
            @Value("${cactus.clients.contabilidade-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(clientRegistrationRepository, authorizedClientService);
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "contabilidade-service")
                .baseUrl(baseUrl)
                .build();
    }
}
