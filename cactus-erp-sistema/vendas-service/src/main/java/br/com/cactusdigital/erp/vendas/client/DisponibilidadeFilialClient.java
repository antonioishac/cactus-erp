package br.com.cactusdigital.erp.vendas.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.List;

/** Produtos que a filial não vende, segundo o cadastro-base. Sem resposta, nada é bloqueado: o padrão é disponível. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DisponibilidadeFilialClient {

    private final RestClient cadastroBaseRestClient;

    /** 422 para produto inativo ou excluído do cadastro. */
    public void exigirAtivos(Collection<Long> produtoIds) {
        br.com.cactusdigital.erp.common.client.ProdutoAtivo.exigir(cadastroBaseRestClient, produtoIds);
    }

    public List<Long> indisponiveis(Long empresaId, Collection<Long> produtoIds) {
        try {
            List<Long> ids = cadastroBaseRestClient.get()
                    .uri(uri -> uri.path("/api/v1/produtos/indisponiveis")
                            .queryParam("empresaId", empresaId)
                            .queryParam("ids", produtoIds.toArray())
                            .build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<Long>>() {});
            return ids != null ? ids : List.of();
        } catch (RestClientException | org.springframework.security.oauth2.core.OAuth2AuthorizationException e) {
            log.warn("Disponibilidade por filial não verificada (empresa {}): {}", empresaId, e.getMessage());
            return List.of();
        }
    }
}
