package br.com.cactusdigital.erp.vendas.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Chama {@code POST /api/v1/contabilizacao/eventos} no {@code contabilidade-service}.
 * <b>Best-effort por desenho</b>: a contabilização nunca pode derrubar nem reverter a
 * operação de negócio, então nenhuma exceção sai deste método — falha vira log. O endpoint
 * é idempotente por (empresa, evento, origemId), então o reenvio manual é seguro.
 * Resposta 4xx (ex.: empresa sem regra para o evento, 422) é situação de negócio esperada
 * (INFO); o resto (5xx, indisponibilidade, token) é WARN.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContabilidadeClient {

    private final RestClient contabilidadeRestClient;

    public void contabilizar(ContabilizarEventoClientRequest request) {
        try {
            contabilidadeRestClient.post()
                    .uri("/api/v1/contabilizacao/eventos")
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            HttpStatusCode status = ex.getStatusCode();
            if (status.is4xxClientError()) {
                log.info("Contabilização não realizada (evento={}, origemId={}, empresaId={}): HTTP {} — {}",
                        request.evento(), request.origemId(), request.empresaId(), status.value(), ex.getResponseBodyAsString());
            } else {
                log.warn("Falha ao contabilizar (evento={}, origemId={}, empresaId={}): HTTP {}",
                        request.evento(), request.origemId(), request.empresaId(), status.value());
            }
        } catch (Exception ex) {
            log.warn("Falha ao contabilizar (evento={}, origemId={}, empresaId={}): {}",
                    request.evento(), request.origemId(), request.empresaId(), ex.toString());
        }
    }

    /**
     * Chama {@code POST /api/v1/contabilizacao/eventos/estorno}. Mesmas regras de
     * {@link #contabilizar}: nunca propaga. 4xx (ex.: 422 "nada a estornar", 404) é INFO.
     */
    public void estornar(EstornarEventoClientRequest request) {
        try {
            contabilidadeRestClient.post()
                    .uri("/api/v1/contabilizacao/eventos/estorno")
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            HttpStatusCode status = ex.getStatusCode();
            if (status.is4xxClientError()) {
                log.info("Estorno contábil não realizado (evento={}, origemId={}, empresaId={}): HTTP {} — {}",
                        request.evento(), request.origemId(), request.empresaId(), status.value(), ex.getResponseBodyAsString());
            } else {
                log.warn("Falha ao estornar contabilização (evento={}, origemId={}, empresaId={}): HTTP {}",
                        request.evento(), request.origemId(), request.empresaId(), status.value());
            }
        } catch (Exception ex) {
            log.warn("Falha ao estornar contabilização (evento={}, origemId={}, empresaId={}): {}",
                    request.evento(), request.origemId(), request.empresaId(), ex.toString());
        }
    }

    /** Chama {@code POST /api/v1/contabilizacao/eventos/ajuste}; nunca propaga. */
    public void ajustar(AjustarEventoClientRequest request) {
        try {
            contabilidadeRestClient.post()
                    .uri("/api/v1/contabilizacao/eventos/ajuste")
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Falha ao ajustar contabilização (evento={}, origemId={}, empresaId={}): {}",
                    request.evento(), request.origemId(), request.empresaId(), ex.toString());
        }
    }
}
