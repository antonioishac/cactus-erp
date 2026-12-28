package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.dto.PrecoForaDoPadraoResponse;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.vendas.dto.ComissaoVendedorPeriodoResponse;
import br.com.cactusdigital.erp.vendas.dto.ProdutoMaisVendidoResponse;
import br.com.cactusdigital.erp.vendas.dto.VendaPeriodoItemResponse;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Acrescenta nomes (vendedor, cliente, produto) às linhas dos relatórios exportados (PDF/Excel) —
 * o vendas-service só guarda ids soltos. Resolve em LOTE: uma chamada ao cadastro-base por tipo
 * (nunca por linha) e, se falhar, o relatório segue com "#id" (ver {@link NomeResolver}).
 * O DTO/JSON da API não muda; só as linhas entregues ao {@code ReportEngine}.
 */
@Service
public class RelatorioVendasNomesService {

    private final VendedorRepository vendedorRepository;
    private final NomeLookup produtos;
    private final NomeLookup clientes;
    private final NomeLookup colaboradores;

    public RelatorioVendasNomesService(VendedorRepository vendedorRepository, RestClient cadastroBaseRestClient) {
        this.vendedorRepository = vendedorRepository;
        this.produtos = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/produtos/nomes");
        this.clientes = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/clientes/nomes");
        this.colaboradores = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/colaboradores/nomes");
    }

    /** Filtro de cabeçalho: nome do vendedor ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomeVendedor(Long vendedorId) {
        if (vendedorId == null) {
            return "Todos";
        }
        return NomeResolver.nomeOuId(nomesDeVendedores(List.of(vendedorId)), vendedorId);
    }

    /** Filtro de cabeçalho: nome do cliente ("#id" se não resolver; "Todos" se sem filtro). */
    public String nomeCliente(Long clienteId) {
        return clienteId != null ? NomeResolver.nomeUnico(clientes, clienteId) : "Todos";
    }

    public List<PrecoForaDoPadraoResponse> precos(List<PrecoForaDoPadraoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(PrecoForaDoPadraoResponse::produtoId).toList());
        return dados.stream().map(d -> new PrecoForaDoPadraoResponse(d.itemId(), d.vendaId(), d.produtoId(),
                NomeResolver.nomeOuId(nomes, d.produtoId()), d.pdvOperadorId(), d.precoPraticado(), d.precoMedio())).toList();
    }

    /** Linhas da proposta comercial: produto pelo nome ("#id" se o cadastro não responder). */
    public List<Map<String, Object>> itensOrcamento(List<br.com.cactusdigital.erp.vendas.dto.VendaOrcamentoItemResponse> itens) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, itens.stream().map(i -> i.produtoId()).toList());
        return ReportRows.comColunas(itens, Map.of("produtoNome",
                (Function<br.com.cactusdigital.erp.vendas.dto.VendaOrcamentoItemResponse, Object>) i -> NomeResolver.nomeOuId(nomes, i.produtoId())));
    }

    public List<Map<String, Object>> vendasPeriodo(List<VendaPeriodoItemResponse> dados) {
        Map<Long, String> vendedores = nomesDeVendedores(dados.stream().map(VendaPeriodoItemResponse::vendedorId).toList());
        Map<Long, String> nomesClientes = NomeResolver.resolver(clientes, dados.stream().map(VendaPeriodoItemResponse::clienteId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "vendedorNome", (Function<VendaPeriodoItemResponse, Object>) d -> NomeResolver.nomeOuId(vendedores, d.vendedorId()),
                "clienteNome", (Function<VendaPeriodoItemResponse, Object>) d -> NomeResolver.nomeOuId(nomesClientes, d.clienteId())));
    }

    public List<Map<String, Object>> produtosMaisVendidos(List<ProdutoMaisVendidoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(ProdutoMaisVendidoResponse::produtoId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "produtoNome", (Function<ProdutoMaisVendidoResponse, Object>) d -> NomeResolver.nomeOuId(nomes, d.produtoId())));
    }

    public List<Map<String, Object>> comissoes(List<ComissaoVendedorPeriodoResponse> dados) {
        Map<Long, String> vendedores = nomesDeVendedores(dados.stream().map(ComissaoVendedorPeriodoResponse::vendedorId).toList());
        return ReportRows.comColunas(dados, Map.of(
                "vendedorNome", (Function<ComissaoVendedorPeriodoResponse, Object>) d -> NomeResolver.nomeOuId(vendedores, d.vendedorId())));
    }

    /** vendedorId (local) -> colaboradorId -> nome no cadastro-base. Ids sem nome ficam fora do mapa ("#id"). */
    private Map<Long, String> nomesDeVendedores(Collection<Long> vendedorIds) {
        List<Long> ids = vendedorIds.stream().filter(Objects::nonNull).distinct().toList();
        Map<Long, String> resultado = new HashMap<>();
        if (ids.isEmpty()) {
            return resultado;
        }
        try {
            Map<Long, Long> colaboradorPorVendedor = new HashMap<>();
            for (Vendedor vendedor : vendedorRepository.findAllById(ids)) {
                colaboradorPorVendedor.put(vendedor.getId(), vendedor.getColaboradorId());
            }
            Map<Long, String> nomes = NomeResolver.resolver(colaboradores, colaboradorPorVendedor.values());
            colaboradorPorVendedor.forEach((vendedorId, colaboradorId) -> {
                String nome = nomes.get(colaboradorId);
                if (nome != null) {
                    resultado.put(vendedorId, nome);
                }
            });
        } catch (RuntimeException e) {
            // relatório nunca quebra por nome de vendedor — cai pra "#id"
            resultado.clear();
        }
        return resultado;
    }
}
