package br.com.cactusdigital.erp.agentes.conciliacao;

import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Chamadas ao financeiro com o token do PRÓPRIO usuário: quem aceita a sugestão precisa ter CAIXA_MOVIMENTAR, e a
 * empresa/permissão dele valem. O agente (client credentials) nunca concilia por conta própria.
 */
@Component
public class FinanceiroConciliacaoHttp implements FinanceiroConciliacaoPorta {

    private final String baseUrl;

    public FinanceiroConciliacaoHttp(@Value("${cactus.clients.financeiro-service.base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @Override
    public Pendencias pendencias(Long contaBancariaId) {
        return cliente().get().uri("/api/v1/conciliacao-bancaria/pendencias?contaBancariaId={c}", contaBancariaId)
                .retrieve().body(Pendencias.class);
    }

    @Override
    public void conciliar(Long extratoItemId, Long movimentoId) {
        cliente().post().uri("/api/v1/conciliacao-bancaria/itens/{i}/conciliar-manual", extratoItemId)
                .body(Map.of("movimentoCaixaBancoId", movimentoId)).retrieve().toBodilessEntity();
    }

    RestClient cliente() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth != null && auth.getPrincipal() instanceof Jwt jwt)) {
            throw new BusinessException(AgentesErrorCode.TOKEN_SEM_EMPRESA);
        }
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(5_000);
        fabrica.setReadTimeout(20_000);
        return RestClient.builder().requestFactory(fabrica).baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + jwt.getTokenValue()).build();
    }
}
