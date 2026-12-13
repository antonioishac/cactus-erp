package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraRelatorioItemResponse;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Acrescenta o nome do fornecedor às linhas do relatório exportado (PDF/Excel) — o compras só guarda
 * {@code fornecedorId}. Uma chamada em lote ao cadastro-base; se falhar, "#id" (ver {@link NomeResolver}).
 */
@Service
public class RelatorioComprasNomesService {

    private final NomeLookup fornecedores;

    public RelatorioComprasNomesService(RestClient cadastroBaseRestClient) {
        this.fornecedores = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/fornecedores/nomes");
    }

    public List<Map<String, Object>> pedidos(List<PedidoCompraRelatorioItemResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(fornecedores, dados.stream().map(PedidoCompraRelatorioItemResponse::fornecedorId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "fornecedorNome", (Function<PedidoCompraRelatorioItemResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.fornecedorId())));
    }

    /** Nome de um único fornecedor (cabeçalho/filtro do relatório); "#id" se não resolver. */
    public String nomeFornecedor(Long fornecedorId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(fornecedores, List.of(fornecedorId)), fornecedorId);
    }
}
