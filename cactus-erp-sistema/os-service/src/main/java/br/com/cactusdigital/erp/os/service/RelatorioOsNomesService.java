package br.com.cactusdigital.erp.os.service;

import br.com.cactusdigital.erp.os.dto.OsAberturaResponse;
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
public class RelatorioOsNomesService {

    private final NomeLookup clientes;

    public RelatorioOsNomesService(RestClient cadastroBaseRestClient) {
        this.clientes = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/clientes/nomes");
    }

    public List<Map<String, Object>> osPorPeriodo(List<OsAberturaResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(clientes, dados.stream().map(OsAberturaResponse::clienteId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "clienteNome", (Function<OsAberturaResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.clienteId())));
    }
}
