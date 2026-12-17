package br.com.cactusdigital.erp.cadastro.config;

import br.com.cactusdigital.erp.common.security.ResourceServerSupport;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

/**
 * Resource Server puro — o cadastro-base-service não hospeda mais o Authorization
 * Server nem tela de login (extraídos pro {@code seguranca-service}); só valida o
 * token contra o JWKS de lá (ver {@code spring.security.oauth2.resourceserver.jwt.jwk-set-uri}
 * no {@code application.yml}) e protege a própria API ({@code /api/v1/**}), mesmo
 * {@link ResourceServerSupport} compartilhado via {@code common} usado por todo serviço.
 */
@Configuration
public class ResourceServerConfig {

    @Bean
    public SecurityFilterChain defaultSecurityFilterChain(
            HttpSecurity http, JwtAuthenticationConverter jwtAuthenticationConverter, ObjectMapper objectMapper) throws Exception {
        ResourceServerSupport.applyBaseline(http, jwtAuthenticationConverter, objectMapper);

        http.authorizeHttpRequests(authorize -> authorize
                .requestMatchers(
                        "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**",
                        "/actuator/health", "/actuator/health/**", "/error")
                .permitAll()
                // Foto de produto é pública (o PDV e a loja carregam por URL, sem token); a chave é um UUID.
                .requestMatchers(HttpMethod.GET, "/api/v1/imagens-produto/*")
                .permitAll()
                .anyRequest().authenticated());

        return http.build();
    }
}
