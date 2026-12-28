package br.com.cactusdigital.erp.loja.config;

import br.com.cactusdigital.erp.common.security.ResourceServerSupport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

/** Resource Server puro — mesmo padrão exato de todo serviço de negócio do monorepo. */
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
                // Carrinho/checkout é alcançado por comprador ANÔNIMO (visitante da loja,
                // sem conta staff) — o token do carrinho é a própria credencial de posse,
                // não uma authority OAuth2. Ver CLAUDE.md, "Fase 13, sub-fase 2 — decisão
                // de segurança". Pedido (o que nasce do checkout) fica fora deste permitAll,
                // atrás do RBAC de sempre — é trabalho de staff/lojista, não do comprador.
                .requestMatchers("/api/v1/carrinhos/**").permitAll()
                // Vitrine: leitura pública do catálogo (só GET), consumida pelo storefront sem login.
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/vitrine/**").permitAll()
                // Conta do comprador: a credencial é o link/sessão, não um JWT.
                .requestMatchers(org.springframework.http.HttpMethod.POST,
                        "/api/v1/vitrine/*/acesso", "/api/v1/vitrine/*/acesso/confirmar", "/api/v1/vitrine/*/acesso/codigo", "/api/v1/vitrine/*/sair",
                        "/api/v1/vitrine/*/meus-pedidos/*/devolucao",
                        "/api/v1/vitrine/*/meus-pedidos/*/avaliacoes", "/api/v1/vitrine/*/frete/cotacao")
                .permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/vitrine/*/minha-conta").permitAll()
                // Push do app: a credencial é o token do aparelho (conferido no serviço).
                .requestMatchers("/api/v1/vitrine/*/push/**").permitAll()
                // Webhook do gateway de pagamento: autenticado por assinatura HMAC, não por JWT.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/pagamentos/webhook/**",
                        "/api/v1/pagamentos/cartao/tokens").permitAll()
                // Página do entregador: a credencial é o token do link (conferido no serviço).
                .requestMatchers("/api/v1/entregas/**").permitAll()
                .anyRequest().authenticated());

        return http.build();
    }
}
