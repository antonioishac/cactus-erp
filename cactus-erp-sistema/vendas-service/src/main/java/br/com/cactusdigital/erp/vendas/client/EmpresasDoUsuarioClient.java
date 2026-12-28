package br.com.cactusdigital.erp.vendas.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Set;

/** Empresas do usuário logado, perguntadas ao seguranca-service com o token dele. */
@Component
public class EmpresasDoUsuarioClient {

    record Acesso(Long empresaId, Set<String> funcionalidades) {
    }

    private final RestClient restClient;

    public EmpresasDoUsuarioClient(@Value("${cactus.clients.seguranca-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    /** Sem usuário no token (chamada de serviço) não há a quem restringir. */
    public boolean consultaEstoqueDe(Long empresaId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth)
                || auth.getToken().getClaim("usuarioId") == null) {
            return true;
        }
        List<Acesso> acessos = restClient.get().uri("/api/v1/auth/empresas-disponiveis")
                .headers(h -> h.setBearerAuth(auth.getToken().getTokenValue()))
                .retrieve().body(new ParameterizedTypeReference<List<Acesso>>() {
                });
        return acessos != null && acessos.stream().anyMatch(a -> a.empresaId().equals(empresaId)
                && a.funcionalidades() != null && a.funcionalidades().contains("ESTOQUE_CONSULTAR"));
    }
}
