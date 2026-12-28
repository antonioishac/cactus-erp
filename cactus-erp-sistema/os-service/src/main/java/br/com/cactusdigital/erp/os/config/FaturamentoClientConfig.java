package br.com.cactusdigital.erp.os.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/** Clientes (Client Credentials) usados no encerramento da OS: estoque e financeiro. */
@Configuration
public class FaturamentoClientConfig {

    @Bean
    public RestClient estoqueRestClient(
            ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            @Value("${cactus.clients.controle-estoque-service.base-url}") String baseUrl) {
        return cliente(registrations, clients, "controle-estoque-service", baseUrl);
    }

    @Bean
    public RestClient financeiroRestClient(
            ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients,
            @Value("${cactus.clients.financeiro-service.base-url}") String baseUrl) {
        return cliente(registrations, clients, "financeiro-service", baseUrl);
    }

    private static RestClient cliente(ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients, String registro, String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registrations, clients);
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, registro)
                .baseUrl(baseUrl)
                .build();
    }
}
