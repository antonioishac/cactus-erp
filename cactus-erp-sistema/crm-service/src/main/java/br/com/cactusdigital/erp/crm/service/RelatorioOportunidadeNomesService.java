package br.com.cactusdigital.erp.crm.service;

import br.com.cactusdigital.erp.crm.dto.OportunidadeResponse;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Acrescenta o nome do cliente às linhas do relatório exportado (PDF/Excel) — o serviço só guarda
 * {@code clienteId}. Uma chamada em lote ao cadastro-base; se falhar, "#id" (ver {@link NomeResolver}).
 */
@Service
public class RelatorioOportunidadeNomesService {

    private final NomeLookup clientes;

    public RelatorioOportunidadeNomesService(RestClient cadastroBaseRestClient) {
        this.clientes = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/clientes/nomes");
    }

    public List<Map<String, Object>> funil(List<OportunidadeResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(clientes, dados.stream().map(OportunidadeResponse::clienteId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "clienteNome", (Function<OportunidadeResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.clienteId())));
    }
}
