package br.com.cactusdigital.erp.agentes.preco;

import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** O token é o do usuário: o producao-service exige PRODUCAO_CONSULTAR e CUSTO_CONSULTAR e filtra pela empresa dele. */
@Component
public class ProducaoPrecoHttp implements ProducaoPrecoPorta {

    private final String baseUrl;

    public ProducaoPrecoHttp(@Value("${cactus.clients.producao-service.base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @Override
    public Alertas alertas(Long perfilId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth != null && auth.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
        }
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        // O alerta calcula ficha por ficha (até 200): pode demorar.
        fabrica.setReadTimeout(Duration.ofSeconds(120));
        return RestClient.builder().requestFactory(fabrica).baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + jwt.getTokenValue()).build()
                .get().uri("/api/v1/precos/alertas?perfilId={id}", perfilId).retrieve().body(Alertas.class);
    }
}
