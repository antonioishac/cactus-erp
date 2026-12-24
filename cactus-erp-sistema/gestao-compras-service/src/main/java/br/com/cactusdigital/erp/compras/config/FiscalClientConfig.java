package br.com.cactusdigital.erp.compras.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

@Configuration
public class FiscalClientConfig {

    @Bean
    public RestClient fiscalRestClient(
            ClientRegistrationRepository clientRegistrationRepository, OAuth2AuthorizedClientService authorizedClientService,
            @Value("${cactus.clients.fiscal-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(clientRegistrationRepository, authorizedClientService);
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "fiscal-service")
                .baseUrl(baseUrl)
                .build();
    }
}
