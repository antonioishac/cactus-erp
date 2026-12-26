package br.com.cactusdigital.erp.estoque.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Marcações de lote/validade/série do produto, mantidas no cadastro-base-service. */
@Service
@RequiredArgsConstructor
public class ControleProdutoService {

    public record Controle(boolean controlaLote, boolean controlaValidade, boolean controlaSerie) {
    }

    private final RestClient cadastroBaseRestClient;

    public Controle consultar(Long produtoId) {
        return cadastroBaseRestClient.get().uri("/api/v1/produtos/{id}", produtoId).retrieve().body(Controle.class);
    }
}
