package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEstoqueResponse;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Acrescenta o nome do produto às linhas dos relatórios exportados (PDF/Excel) — o estoque só guarda
 * {@code produtoId}. Uma chamada em lote ao cadastro-base por relatório; se falhar, "#id" (ver
 * {@link NomeResolver}). O DTO/JSON da API não muda.
 */
@Service
public class RelatorioEstoqueNomesService {

    private final NomeLookup produtos;

    public RelatorioEstoqueNomesService(RestClient cadastroBaseRestClient) {
        this.produtos = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/produtos/nomes");
    }

    public List<Map<String, Object>> saldos(List<SaldoEstoqueResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(SaldoEstoqueResponse::produtoId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "produtoNome", (Function<SaldoEstoqueResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.produtoId())));
    }

    public List<Map<String, Object>> curvaAbc(List<CurvaAbcItemResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(CurvaAbcItemResponse::produtoId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "produtoNome", (Function<CurvaAbcItemResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.produtoId())));
    }

    /** Nome de um único produto (cabeçalho da ficha de movimentação); "#id" se não resolver. */
    public String nomeProduto(Long produtoId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(produtos, List.of(produtoId)), produtoId);
    }
}
