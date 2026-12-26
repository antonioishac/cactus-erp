package br.com.cactusdigital.erp.bi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Sem client de serviço: repassa o token do usuário, então valem as permissões dele no producao-service. */
@Configuration
public class ProducaoClientConfig {

    @Bean
    public RestClient producaoRestClient(@Value("${cactus.clients.producao-service.base-url}") String baseUrl) {
        return RestClient.builder().baseUrl(baseUrl).build();
    }
}
