package br.com.cactusdigital.erp.agentes.preco;

import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Altera o preço pelo PATCH do cadastro-base com o token do PRÓPRIO usuário: quem aceita precisa de
 * CADASTRO_PRODUTO_EDITAR. O cadastro carimba o produto, então o PDV recebe o preço pelo cursor de sincronização normal.
 */
@Component
public class CadastroPrecoHttp implements CadastroPrecoPorta {

    private final String baseUrl;

    public CadastroPrecoHttp(@Value("${cactus.clients.cadastro-base-service.base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @Override
    public void atualizarPrecoVenda(Long produtoId, BigDecimal novoPreco) {
        cliente().patch().uri("/api/v1/produtos/{id}/preco-venda", produtoId)
                .body(Map.of("valorVenda", novoPreco)).retrieve().toBodilessEntity();
    }

    RestClient cliente() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth != null && auth.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
        }
        // JDK HttpClient (e não HttpURLConnection, que não suporta PATCH).
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(fabrica).baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + jwt.getTokenValue()).build();
    }
}
