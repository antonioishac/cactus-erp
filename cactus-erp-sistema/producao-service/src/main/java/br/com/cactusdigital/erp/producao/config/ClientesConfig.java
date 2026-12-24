package br.com.cactusdigital.erp.producao.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/** Clientes Client Credentials, do cadastro-base, do estoque e da contabilidade. */
@Configuration
public class ClientesConfig {

    @Bean
    public RestClient cadastroBaseRestClient(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            @Value("${cactus.clients.cadastro-base-service.base-url}") String baseUrl) {
        return restClient(registrations, clients, baseUrl);
    }

    @Bean
    public RestClient estoqueRestClient(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            @Value("${cactus.clients.controle-estoque-service.base-url}") String baseUrl) {
        return restClient(registrations, clients, baseUrl);
    }

    @Bean
    public RestClient contabilidadeApiRestClient(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            @Value("${cactus.clients.contabilidade-service.base-url}") String baseUrl) {
        return restClient(registrations, clients, baseUrl);
    }

    private static RestClient restClient(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registrations, clients);
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "producao-service")
                .baseUrl(baseUrl)
                .build();
    }
}
