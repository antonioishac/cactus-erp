package br.com.cactusdigital.erp.producao.client;

import java.util.List;
import java.util.Map;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class EstoqueMovimentosRestClient implements EstoqueMovimentos {

    private record Deposito(Long empresaId) {
    }

    private final RestClient restClient;

    public EstoqueMovimentosRestClient(@Qualifier("estoqueRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Movimento lancar(Lancamento lancamento) {
        try {
            return restClient.post().uri("/api/v1/movimentos").body(lancamento).retrieve().body(Movimento.class);
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status != 400 && status != 404 && status != 422) {
                throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
            }
            ProblemDetail problema = e.getResponseBodyAs(ProblemDetail.class);
            String motivo = problema != null && problema.getDetail() != null ? problema.getDetail() : e.getStatusText();
            throw new BusinessException(ProducaoErrorCode.ESTOQUE_RECUSOU,
                    "Produto " + lancamento.produtoId() + ": " + motivo);
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public void publicarComposicao(Composicao composicao) {
        try {
            restClient.put().uri("/api/v1/composicoes-venda").body(composicao).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public void reservar(Long ordemId, List<ItemReserva> itens) {
        try {
            restClient.put().uri("/api/v1/reservas/ORDEM_PRODUCAO/{id}", ordemId)
                    .body(Map.of("itens", itens, "parcial", true))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }

    @Override
    public Long empresaDoDeposito(Long depositoId) {
        try {
            return restClient.get().uri("/api/v1/depositos/{id}", depositoId).retrieve().body(Deposito.class).empresaId();
        } catch (HttpClientErrorException.NotFound e) {
            throw new BusinessException(ProducaoErrorCode.DEPOSITO_INVALIDO);
        } catch (RestClientException e) {
            throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
        }
    }
}
