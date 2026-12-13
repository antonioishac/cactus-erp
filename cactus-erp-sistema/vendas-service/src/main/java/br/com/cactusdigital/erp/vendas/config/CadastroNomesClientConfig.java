package br.com.cactusdigital.erp.vendas.config;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/**
 * Cliente OAuth2 (Client Credentials, somente leitura) do {@code cadastro-base-service} — resolve
 * nome de produto/cliente/colaborador em lote só pra exportação de relatórios (PDF/Excel).
 * Mesmo padrão de {@link EstoqueClientConfig}; manager próprio (não exposto como bean) pra não
 * disputar injeção com os já existentes.
 */
@Configuration
public class CadastroNomesClientConfig {

    @Bean
    public RestClient cadastroBaseRestClient(
            ClientRegistrationRepository clientRegistrationRepository, OAuth2AuthorizedClientService authorizedClientService,
            @Value("${cactus.clients.cadastro-base-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(clientRegistrationRepository, authorizedClientService);
        return ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "cadastro-base-service")
                .baseUrl(baseUrl)
                .build();
    }
}
