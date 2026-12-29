package br.com.cactusdigital.erp.sincronizacao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.sincronizacao.exception.SincronizacaoErrorCode;
import java.util.Map;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Repasse dos pedidos da loja para o PDV; o JSON da loja segue como veio. */
@Component
public class LojaClient {

    private final RestClient restClient;

    public LojaClient(RestClient lojaRestClient) {
        this.restClient = lojaRestClient;
    }

    public String pedidosAbertos(Long empresaId) {
        try {
            return restClient.get().uri("/api/v1/pdv-pedidos?empresaId={e}", empresaId).retrieve().body(String.class);
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }

    public String opcoes(Long empresaId) {
        try {
            return restClient.get().uri("/api/v1/pdv-opcoes?empresaId={e}", empresaId).retrieve().body(String.class);
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }

    public String ofertas(Long empresaId) {
        try {
            return restClient.get().uri("/api/v1/pdv-ofertas?empresaId={e}", empresaId).retrieve().body(String.class);
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }

    public void cancelar(Long empresaId, Long pedidoId, String motivo) {
        try {
            restClient.post().uri("/api/v1/pdv-pedidos/{id}/cancelar?empresaId={e}", pedidoId, empresaId)
                    .body(Map.of("motivo", motivo)).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            throw recusa(ex);
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }

    /** Recusa de regra da loja (etapa, situação, pedido de outra filial) chega ao caixa com o mesmo status e motivo. */
    private static RuntimeException recusa(HttpClientErrorException ex) {
        int status = ex.getStatusCode().value();
        if (status != 400 && status != 404 && status != 409 && status != 422) {
            return new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
        ProblemDetail problema = ex.getResponseBodyAs(ProblemDetail.class);
        return new ResponseStatusException(ex.getStatusCode(), problema == null ? null : problema.getDetail());
    }

    public void avancar(Long empresaId, Long pedidoId, String etapa) {
        try {
            restClient.post().uri("/api/v1/pdv-pedidos/{id}/avancar?empresaId={e}&etapa={t}", pedidoId, empresaId, etapa)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            throw recusa(ex);
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }
}
