package br.com.cactusdigital.erp.producao.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class CustoEstoqueRestClient implements CustoEstoque {

    private static final int LOTE = 200;

    private record Item(Long produtoId, BigDecimal custoMedio) {
    }

    private final RestClient restClient;

    public CustoEstoqueRestClient(@Qualifier("estoqueRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Map<Long, BigDecimal> custosMedios(Long empresaId, List<Long> produtoIds) {
        Map<Long, BigDecimal> custos = new HashMap<>();
        for (int i = 0; i < produtoIds.size(); i += LOTE) {
            String ids = produtoIds.subList(i, Math.min(i + LOTE, produtoIds.size())).stream()
                    .map(String::valueOf).collect(Collectors.joining(","));
            try {
                restClient.get().uri("/api/v1/saldos/custo-medio?empresaId={e}&produtoIds={ids}", empresaId, ids)
                        .retrieve().body(new ParameterizedTypeReference<List<Item>>() {
                        })
                        .forEach(item -> custos.put(item.produtoId(), item.custoMedio()));
            } catch (RestClientException e) {
                throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
            }
        }
        return custos;
    }
}
