package br.com.cactusdigital.erp.vendas.client;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Consulta ao {@code fiscal-service}. Falha de comunicação propaga: sem resposta, não se cancela a venda. */
@Service
@RequiredArgsConstructor
public class FiscalClient {

    private final RestClient fiscalRestClient;

    public boolean temDevolucao(Long vendaId) {
        return !Boolean.FALSE.equals(fiscalRestClient.get()
                .uri("/api/v1/notas-fiscais/de-venda/{vendaId}/tem-devolucao", vendaId)
                .retrieve()
                .body(Boolean.class));
    }
}
