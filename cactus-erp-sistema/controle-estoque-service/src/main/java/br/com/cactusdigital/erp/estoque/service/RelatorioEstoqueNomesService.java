package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.EstoqueNegativoResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueParadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SugestaoReposicaoResponse;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportRows;
import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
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
    private final NomeLookup depositos;

    public RelatorioEstoqueNomesService(RestClient cadastroBaseRestClient, DepositoRepository depositoRepository) {
        // depósito é dado local do estoque — sem HTTP
        this.depositos = ids -> {
            Map<Long, String> nomes = new java.util.HashMap<>();
            depositoRepository.findAllById(ids).forEach(d -> nomes.put(d.getId(), d.getNome()));
            return nomes;
        };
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

    public List<SugestaoReposicaoResponse> reposicao(List<SugestaoReposicaoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(SugestaoReposicaoResponse::produtoId).toList());
        return dados.stream().map(d -> new SugestaoReposicaoResponse(d.produtoId(), NomeResolver.nomeOuId(nomes, d.produtoId()),
                d.quantidadeDisponivel(), d.consumoDiario(), d.diasCobertura(), d.quantidadeSugerida(), d.urgencia())).toList();
    }

    public List<br.com.cactusdigital.erp.estoque.dto.ContagemSugeridaResponse> contagemSugerida(List<br.com.cactusdigital.erp.estoque.dto.ContagemSugeridaResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(d -> d.produtoId()).toList());
        return dados.stream().map(d -> new br.com.cactusdigital.erp.estoque.dto.ContagemSugeridaResponse(d.produtoId(),
                NomeResolver.nomeOuId(nomes, d.produtoId()), d.pontos(), d.motivos())).toList();
    }

    public List<EstoqueParadoResponse> parados(List<EstoqueParadoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(EstoqueParadoResponse::produtoId).toList());
        return dados.stream().map(d -> new EstoqueParadoResponse(d.produtoId(), NomeResolver.nomeOuId(nomes, d.produtoId()),
                d.quantidade(), d.valorImobilizado(), d.ultimaSaida(), d.sugestao(), d.motivo())).toList();
    }

    public org.springframework.data.domain.Page<br.com.cactusdigital.erp.estoque.dto.VencimentoLoteResponse> vencimentos(
            org.springframework.data.domain.Page<br.com.cactusdigital.erp.estoque.dto.VencimentoLoteResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(d -> d.produtoId()).distinct().toList());
        return dados.map(d -> new br.com.cactusdigital.erp.estoque.dto.VencimentoLoteResponse(d.loteId(), d.codigo(),
                d.produtoId(), NomeResolver.nomeOuId(nomes, d.produtoId()), d.depositoId(), d.depositoNome(),
                d.dataValidade(), d.diasParaVencer(), d.quantidade(), d.valorEmRisco(), d.sugestao(), d.motivo()));
    }

    public List<br.com.cactusdigital.erp.estoque.dto.PerdaSuspeitaResponse> perdas(
            List<br.com.cactusdigital.erp.estoque.dto.PerdaSuspeitaResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream()
                .map(br.com.cactusdigital.erp.estoque.dto.PerdaSuspeitaResponse::produtoId)
                .filter(java.util.Objects::nonNull).toList());
        return dados.stream()
                .map(d -> d.produtoId() == null ? d : d.comNome(NomeResolver.nomeOuId(nomes, d.produtoId())))
                .toList();
    }

    public List<EstoqueNegativoResponse> negativos(List<EstoqueNegativoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(EstoqueNegativoResponse::produtoId).toList());
        return dados.stream().map(d -> new EstoqueNegativoResponse(d.produtoId(), NomeResolver.nomeOuId(nomes, d.produtoId()),
                d.depositoNome(), d.quantidade())).toList();
    }

    public org.springframework.data.domain.Page<br.com.cactusdigital.erp.estoque.dto.PontoReposicaoResponse> pontos(
            org.springframework.data.domain.Page<br.com.cactusdigital.erp.estoque.dto.PontoReposicaoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(d -> d.produtoId()).toList());
        return dados.map(d -> new br.com.cactusdigital.erp.estoque.dto.PontoReposicaoResponse(d.id(), d.produtoId(),
                NomeResolver.nomeOuId(nomes, d.produtoId()), d.depositoId(), d.depositoNome(), d.estoqueMinimo(),
                d.estoqueMaximo(), d.pontoPedido()));
    }

    public List<br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse> abaixoDoPonto(
            List<br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse> dados) {
        Map<Long, String> nomes = NomeResolver.resolver(produtos, dados.stream().map(d -> d.produtoId()).toList());
        return dados.stream().map(d -> new br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse(d.produtoId(),
                NomeResolver.nomeOuId(nomes, d.produtoId()), d.depositoId(), d.depositoNome(), d.quantidadeDisponivel(),
                d.estoqueMinimo(), d.pontoPedido(), d.estoqueMaximo(), d.quantidadeSugerida())).toList();
    }

    /** Nomes em lote; ids sem resposta ficam fora do mapa. */
    public Map<Long, String> nomesProdutos(List<Long> ids) {
        return NomeResolver.resolver(produtos, ids.stream().distinct().toList());
    }

    /** Nome de um único produto (cabeçalho da ficha de movimentação); "#id" se não resolver. */
    public String nomeProduto(Long produtoId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(produtos, List.of(produtoId)), produtoId);
    }

    /** Nome de um único depósito (cabeçalho); "#id" se não resolver. */
    public String nomeDeposito(Long depositoId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(depositos, List.of(depositoId)), depositoId);
    }
}
