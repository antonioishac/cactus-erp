package br.com.cactusdigital.erp.sincronizacao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.sincronizacao.exception.SincronizacaoErrorCode;
import java.util.function.Supplier;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Repasse de orçamentos e vendedores para o PDV; o JSON de vendas segue como veio. */
@Component
public class VendasClient {

    private final RestClient restClient;

    public VendasClient(RestClient vendasRestClient) {
        this.restClient = vendasRestClient;
    }

    public String orcamentos(Long empresaId) {
        return chamar(() -> restClient.get().uri("/api/v1/pdv-orcamentos?empresaId={e}", empresaId)
                .retrieve().body(String.class));
    }

    public String reservar(Long empresaId, Long id, String referencia) {
        return chamar(() -> restClient.post()
                .uri("/api/v1/pdv-orcamentos/{id}/reservar?empresaId={e}&referencia={r}", id, empresaId, referencia)
                .retrieve().body(String.class));
    }

    public void liberar(Long empresaId, Long id, String referencia) {
        chamar(() -> restClient.post()
                .uri("/api/v1/pdv-orcamentos/{id}/liberar?empresaId={e}&referencia={r}", id, empresaId, referencia)
                .retrieve().toBodilessEntity());
    }

    public String vendedores() {
        return chamar(() -> restClient.get().uri("/api/v1/pdv-vendedores").retrieve().body(String.class));
    }

    /** Recusa de regra (já vendido, vencido, inexistente) chega ao caixa com o mesmo status e motivo. */
    private static <T> T chamar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (HttpClientErrorException ex) {
            int status = ex.getStatusCode().value();
            if (status == 404 || status == 409 || status == 422) {
                ProblemDetail problema = ex.getResponseBodyAs(ProblemDetail.class);
                throw new ResponseStatusException(ex.getStatusCode(), problema == null ? null : problema.getDetail());
            }
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_VENDAS, ex.getMessage());
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_VENDAS, ex.getMessage());
        }
    }
}
