package br.com.cactusdigital.erp.producao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ProdutoCatalogoRestClient implements ProdutoCatalogo {

    private final RestClient restClient;

    public ProdutoCatalogoRestClient(@Qualifier("cadastroBaseRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void exigirAtivos(java.util.Collection<Long> produtoIds) {
        br.com.cactusdigital.erp.common.client.ProdutoAtivo.exigir(restClient, produtoIds);
    }

    @Override
    public void atualizarCusto(Long produtoId, java.math.BigDecimal valorCusto) {
        try {
            restClient.patch().uri("/api/v1/produtos/{id}/custo", produtoId)
                    .body(java.util.Map.of("valorCusto", valorCusto)).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public ProdutoInfo buscar(Long produtoId) {
        try {
            return restClient.get().uri("/api/v1/produtos/{id}", produtoId).retrieve().body(ProdutoInfo.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new BusinessException(ProducaoErrorCode.PRODUTO_NAO_ENCONTRADO, "Produto " + produtoId + " não encontrado no cadastro");
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }
}
