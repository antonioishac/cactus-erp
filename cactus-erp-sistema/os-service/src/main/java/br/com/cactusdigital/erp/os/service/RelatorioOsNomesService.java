package br.com.cactusdigital.erp.os.service;

import br.com.cactusdigital.erp.os.dto.OsAberturaResponse;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.os.repository.OsStatusRepository;
import java.util.HashMap;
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
    private final NomeLookup empresas;
    private final NomeLookup status;

    public RelatorioOsNomesService(RestClient cadastroBaseRestClient, OsStatusRepository osStatusRepository) {
        this.clientes = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/clientes/nomes");
        this.empresas = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/empresas/nomes");
        // status de OS é dado local do os-service — sem HTTP
        this.status = ids -> {
            Map<Long, String> nomes = new HashMap<>();
            osStatusRepository.findAllById(ids).forEach(s -> nomes.put(s.getId(), s.getNome()));
            return nomes;
        };
    }

    /** Filtro de cabeçalho: nome da empresa ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomeEmpresa(Long empresaId) {
        return empresaId != null ? NomeResolver.nomeUnico(empresas, empresaId) : "Todos";
    }

    /** Filtro de cabeçalho: nome do status da OS ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomeStatus(Long statusId) {
        return statusId != null ? NomeResolver.nomeUnico(status, statusId) : "Todos";
    }

    public List<Map<String, Object>> osPorPeriodo(List<OsAberturaResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(clientes, dados.stream().map(OsAberturaResponse::clienteId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "clienteNome", (Function<OsAberturaResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.clienteId())));
    }
}
