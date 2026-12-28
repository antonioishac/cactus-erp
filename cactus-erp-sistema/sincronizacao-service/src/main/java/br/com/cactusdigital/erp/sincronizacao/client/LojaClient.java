package br.com.cactusdigital.erp.sincronizacao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.sincronizacao.exception.SincronizacaoErrorCode;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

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

    public void cancelar(Long empresaId, Long pedidoId, String motivo) {
        try {
            restClient.post().uri("/api/v1/pdv-pedidos/{id}/cancelar?empresaId={e}", pedidoId, empresaId)
                    .body(Map.of("motivo", motivo)).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }

    public void avancar(Long empresaId, Long pedidoId, String etapa) {
        try {
            restClient.post().uri("/api/v1/pdv-pedidos/{id}/avancar?empresaId={e}&etapa={t}", pedidoId, empresaId, etapa)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_LOJA, ex.getMessage());
        }
    }
}
