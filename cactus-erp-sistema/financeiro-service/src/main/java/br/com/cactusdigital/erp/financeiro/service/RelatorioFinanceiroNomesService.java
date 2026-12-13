package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import br.com.cactusdigital.erp.financeiro.dto.TituloEmAbertoResponse;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Acrescenta nomes (cliente/fornecedor e empresa) aos relatórios exportados (PDF/Excel) — o
 * financeiro só guarda ids soltos. Uma chamada em lote ao cadastro-base por relatório; se falhar,
 * "#id" (ver {@link NomeResolver}). O DTO/JSON da API não muda.
 */
@Service
public class RelatorioFinanceiroNomesService {

    private final NomeLookup clientes;
    private final NomeLookup fornecedores;
    private final NomeLookup empresas;

    public RelatorioFinanceiroNomesService(RestClient cadastroBaseRestClient) {
        this.clientes = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/clientes/nomes");
        this.fornecedores = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/fornecedores/nomes");
        this.empresas = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/empresas/nomes");
    }

    /** Linhas do relatório de títulos em aberto + {@code pessoaNome} (cliente se RECEBER, fornecedor se PAGAR). */
    public List<Map<String, Object>> titulosEmAberto(TipoTituloRelatorio tipo, List<TituloEmAbertoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(lookupDaPessoa(tipo), dados.stream().map(TituloEmAbertoResponse::pessoaId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "pessoaNome", (Function<TituloEmAbertoResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.pessoaId())));
    }

    /** Filtro de cabeçalho: nome do cliente/fornecedor ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomePessoa(TipoTituloRelatorio tipo, Long pessoaId) {
        return pessoaId != null ? NomeResolver.nomeUnico(lookupDaPessoa(tipo), pessoaId) : "Todos";
    }

    /** Filtro de cabeçalho: nome da empresa ("#id" se não resolver). */
    public String nomeEmpresa(Long empresaId) {
        return empresaId != null ? NomeResolver.nomeUnico(empresas, empresaId) : "Todas";
    }

    private NomeLookup lookupDaPessoa(TipoTituloRelatorio tipo) {
        return tipo == TipoTituloRelatorio.RECEBER ? clientes : fornecedores;
    }
}
