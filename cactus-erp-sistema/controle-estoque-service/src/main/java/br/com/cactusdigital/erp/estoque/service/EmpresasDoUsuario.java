package br.com.cactusdigital.erp.estoque.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Set;

/** Empresas do usuário logado e o que ele pode em cada uma, perguntadas ao seguranca-service com o token dele. */
@Component
public class EmpresasDoUsuario {

    public record Acesso(Long empresaId, Set<String> funcionalidades) {

        boolean pode(String funcionalidade) {
            return funcionalidades != null && funcionalidades.contains(funcionalidade);
        }
    }

    private final RestClient restClient;

    public EmpresasDoUsuario(@Value("${cactus.clients.seguranca-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public List<Acesso> listar() {
        var auth = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
        return restClient.get().uri("/api/v1/auth/empresas-disponiveis")
                .headers(h -> h.setBearerAuth(auth.getToken().getTokenValue()))
                .retrieve().body(new ParameterizedTypeReference<List<Acesso>>() {
                });
    }
}
