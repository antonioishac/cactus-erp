package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Nomes dos filtros de cabeçalho dos indicadores exportados (PDF/Excel): empresa (cadastro-base) e
 * depósito (controle-estoque). O BI só guarda ids soltos; se o lookup falhar, "#id" (ver {@link NomeResolver}).
 */
@Service
public class RelatorioBiNomesService {

    private final NomeLookup empresas;
    private final NomeLookup depositos;

    public RelatorioBiNomesService(RestClient cadastroBaseRestClient, RestClient estoqueRestClient) {
        this.empresas = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/empresas/nomes");
        this.depositos = new NomeLookupRestClient(estoqueRestClient, "/api/v1/depositos/nomes");
    }

    /** Nome da empresa ("#id" se não resolver; "Todas" se sem filtro). */
    public String nomeEmpresa(Long empresaId) {
        return empresaId != null ? NomeResolver.nomeUnico(empresas, empresaId) : "Todas";
    }

    /** Nome do depósito ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomeDeposito(Long depositoId) {
        return depositoId != null ? NomeResolver.nomeUnico(depositos, depositoId) : "Todos";
    }
}
