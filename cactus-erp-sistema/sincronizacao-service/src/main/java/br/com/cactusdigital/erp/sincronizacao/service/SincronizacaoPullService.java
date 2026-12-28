package br.com.cactusdigital.erp.sincronizacao.service;

import br.com.cactusdigital.erp.sincronizacao.client.CadastroBaseClient;
import br.com.cactusdigital.erp.sincronizacao.client.EstoqueClient;
import br.com.cactusdigital.erp.sincronizacao.client.SegurancaClient;
import br.com.cactusdigital.erp.sincronizacao.dto.ClienteSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.ConfiguracaoLojaSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.FormaPagamentoSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.OperadorSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.ProdutoBalancaSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.ProdutoSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.PullResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.SaldoAgregadoSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.TabelaPrecoSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.UpstreamPage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Composição do pull ERP→PDV (Fase 6) — orquestra os três clients (cadastro-base/
 * estoque/segurança). Facade deliberada: cada método é uma composição pequena e
 * independente (não há estado nem regra de negócio compartilhada entre eles), agrupar
 * num serviço só evita 6 classes de uma linha de orquestração cada — ver
 * FASE6_SINCRONIZACAO_PDV.md seção 4.2 ("compõe cadastro-base + saldo agregado...
 * trabalho de orquestração").
 * <p>
 * Este serviço NÃO decide regra de negócio nenhuma (não recalcula tributação, não
 * valida limite de crédito) — só traduz formato e compõe, ver seção 4.3.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SincronizacaoPullService {

    private static final int TAMANHO_PAGINA_PADRAO = 100;

    private final CadastroBaseClient cadastroBaseClient;
    private final EstoqueClient estoqueClient;
    private final SegurancaClient segurancaClient;

    /**
     * "Tem em outra loja?": a loja só enxerga filiais com a mesma raiz de CNPJ (mesma pessoa jurídica) — empresas
     * de outro CNPJ na mesma instalação ficam de fora.
     */
    public List<br.com.cactusdigital.erp.sincronizacao.dto.SaldoOutraLojaResponse> saldoEmOutrasLojas(Long lojaId, Long produtoId) {
        var empresas = new java.util.ArrayList<br.com.cactusdigital.erp.sincronizacao.dto.FilialSincronizacaoResponse>();
        for (int pagina = 0; ; pagina++) {
            var resposta = cadastroBaseClient.listarEmpresas(pagina, TAMANHO_PAGINA_PADRAO);
            empresas.addAll(resposta.conteudo());
            if (resposta.ultimaPagina() || resposta.conteudo().isEmpty()) {
                break;
            }
        }
        String raiz = empresas.stream().filter(e -> lojaId.equals(e.id())).map(e -> raizCnpj(e.cnpj()))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        if (raiz == null) {
            return List.of();
        }
        return empresas.stream()
                .filter(e -> !lojaId.equals(e.id()) && raiz.equals(raizCnpj(e.cnpj())))
                .map(e -> new br.com.cactusdigital.erp.sincronizacao.dto.SaldoOutraLojaResponse(e.id(),
                        e.nomeFantasia() != null && !e.nomeFantasia().isBlank() ? e.nomeFantasia() : e.razaoSocial(),
                        estoqueClient.agregarPorEmpresaEProdutos(e.id(), List.of(produtoId)).stream()
                                .map(SaldoAgregadoSincronizacaoResponse::quantidadeDisponivel)
                                .findFirst().orElse(BigDecimal.ZERO)))
                .toList();
    }

    /** "Onde está?": endereços do produto nos depósitos da própria loja. */
    public List<br.com.cactusdigital.erp.sincronizacao.dto.LocalizacaoSincronizacaoResponse> localizacao(Long lojaId,
            Long produtoId) {
        return estoqueClient.localizar(lojaId, produtoId);
    }

    private static String raizCnpj(String cnpj) {
        return cnpj != null && cnpj.length() == 14 ? cnpj.substring(0, 8) : null;
    }

    public PullResponse<ProdutoSincronizacaoResponse> pullProdutos(Long lojaId, Instant desde, int pagina) {
        UpstreamPage<ProdutoSincronizacaoResponse> upstream = cadastroBaseClient.listarProdutos(desde, pagina, TAMANHO_PAGINA_PADRAO);

        List<Long> produtoIds = upstream.conteudo().stream().map(ProdutoSincronizacaoResponse::id).toList();
        Map<Long, SaldoAgregadoSincronizacaoResponse> saldosPorProduto = saldosOuVazio(lojaId, produtoIds);

        java.util.Set<Long> indisponiveis = new java.util.HashSet<>(cadastroBaseClient.produtosIndisponiveis(lojaId, produtoIds));

        List<ProdutoSincronizacaoResponse> comEstoque = upstream.conteudo().stream()
                .map(produto -> indisponiveis.contains(produto.id()) ? produto.inativado() : produto)
                .map(produto -> {
                    SaldoAgregadoSincronizacaoResponse saldo = saldosPorProduto.get(produto.id());
                    return produto.comEstoque(saldo != null ? saldo.quantidadeDisponivel() : BigDecimal.ZERO);
                })
                .toList();

        Instant proximoCursor = maiorData(upstream.conteudo().stream().map(ProdutoSincronizacaoResponse::dataAtualizacao).toList(), desde);
        return PullResponse.of(new UpstreamPage<>(comEstoque, upstream.paginaAtual(), upstream.tamanhoPagina(),
                upstream.totalRegistros(), upstream.totalPaginas(), upstream.primeiraPagina(), upstream.ultimaPagina()), proximoCursor);
    }

    /**
     * Estoque fora do ar NÃO pode travar o cadastro de produto no caixa (antes a página inteira respondia 502 e nenhum
     * produto novo chegava ao PDV). Sem o saldo o produto segue com 0 e o pull {@code /saldos} (cursor próprio) corrige
     * quando o estoque voltar; o importador do PDV só usa este saldo na carga de produto novo.
     */
    private Map<Long, SaldoAgregadoSincronizacaoResponse> saldosOuVazio(Long lojaId, List<Long> produtoIds) {
        try {
            return estoqueClient.agregarPorEmpresaEProdutos(lojaId, produtoIds).stream()
                    .collect(Collectors.toMap(SaldoAgregadoSincronizacaoResponse::produtoId, Function.identity(), (a, b) -> a));
        } catch (BusinessException ex) {
            log.warn("Estoque indisponível no pull de produtos (loja {}): produtos seguem com saldo 0 até o pull de saldos — {}",
                    lojaId, ex.getMessage());
            return Map.of();
        }
    }

    /**
     * Saldo de estoque da loja dos produtos cujo saldo mudou desde o cursor (compra recebida, ajuste, inventário...).
     * O pull de produto só traz o saldo quando o CADASTRO do produto muda; este cobre o resto.
     */
    public PullResponse<br.com.cactusdigital.erp.sincronizacao.dto.SaldoAlteradoSincronizacaoResponse> pullSaldos(
            Long lojaId, Instant desde, int pagina) {
        var conteudo = estoqueClient.saldosAlterados(lojaId, desde, pagina, TAMANHO_PAGINA_PADRAO);
        Instant proximoCursor = maiorData(conteudo.stream()
                .map(br.com.cactusdigital.erp.sincronizacao.dto.SaldoAlteradoSincronizacaoResponse::dataAtualizacao).toList(), desde);
        boolean ultima = conteudo.size() < TAMANHO_PAGINA_PADRAO;
        return new PullResponse<>(conteudo, proximoCursor, pagina, TAMANHO_PAGINA_PADRAO, conteudo.size(),
                ultima ? pagina + 1 : pagina + 2, ultima);
    }

    public PullResponse<ClienteSincronizacaoResponse> pullClientes(Instant desde, int pagina) {
        UpstreamPage<ClienteSincronizacaoResponse> upstream = cadastroBaseClient.listarClientes(desde, pagina, TAMANHO_PAGINA_PADRAO);
        Instant proximoCursor = maiorData(upstream.conteudo().stream().map(ClienteSincronizacaoResponse::dataAtualizacao).toList(), desde);
        return PullResponse.of(upstream, proximoCursor);
    }

    public PullResponse<TabelaPrecoSincronizacaoResponse> pullTabelasPreco(Instant desde, int pagina) {
        UpstreamPage<TabelaPrecoSincronizacaoResponse> upstream = cadastroBaseClient.listarTabelasPreco(desde, pagina, TAMANHO_PAGINA_PADRAO);
        Instant proximoCursor = maiorData(upstream.conteudo().stream().map(TabelaPrecoSincronizacaoResponse::dataAtualizacao).toList(), desde);
        return PullResponse.of(upstream, proximoCursor);
    }

    public PullResponse<FormaPagamentoSincronizacaoResponse> pullFormasPagamento(Instant desde, int pagina) {
        UpstreamPage<FormaPagamentoSincronizacaoResponse> upstream = cadastroBaseClient.listarFormasPagamento(desde, pagina, TAMANHO_PAGINA_PADRAO);
        Instant proximoCursor = maiorData(upstream.conteudo().stream().map(FormaPagamentoSincronizacaoResponse::dataAtualizacao).toList(), desde);
        return PullResponse.of(upstream, proximoCursor);
    }

    public ConfiguracaoLojaSincronizacaoResponse pullConfiguracaoLoja(Long lojaId) {
        return cadastroBaseClient.buscarConfiguracaoLoja(lojaId).comEmitente(cadastroBaseClient.buscarEmitente(lojaId));
    }

    /** Sem cursor — lista completa a cada chamada (volume por loja é pequeno, ver
     * FASE6_SINCRONIZACAO_PDV.md seção 2.1 "Operador"). */
    public List<OperadorSincronizacaoResponse> pullOperadores(Long lojaId) {
        return segurancaClient.listarOperadoresPorEmpresa(lojaId);
    }

    /** Caminho B da seção 7.2 — payload reduzido pra balança de rede autônoma. */
    public PullResponse<ProdutoBalancaSincronizacaoResponse> pullProdutosBalanca(Long lojaId, Instant desde, int pagina) {
        UpstreamPage<ProdutoSincronizacaoResponse> upstream = cadastroBaseClient.listarProdutos(desde, pagina, TAMANHO_PAGINA_PADRAO);

        java.util.Set<Long> indisponiveis = new java.util.HashSet<>(cadastroBaseClient.produtosIndisponiveis(lojaId,
                upstream.conteudo().stream().map(ProdutoSincronizacaoResponse::id).toList()));

        List<ProdutoBalancaSincronizacaoResponse> conteudo = upstream.conteudo().stream()
                .filter(produto -> produto.codigoBalanca() != null && !indisponiveis.contains(produto.id()))
                .map(produto -> new ProdutoBalancaSincronizacaoResponse(
                        produto.codigoBalanca(),
                        truncar(produto.nome(), 20),
                        produto.valorVenda(),
                        "KG".equalsIgnoreCase(produto.produtoUnidadeSigla()),
                        null,
                        produto.dataAtualizacao()))
                .toList();

        Instant proximoCursor = maiorData(upstream.conteudo().stream().map(ProdutoSincronizacaoResponse::dataAtualizacao).toList(), desde);
        return new PullResponse<>(conteudo, proximoCursor, upstream.paginaAtual(), upstream.tamanhoPagina(),
                upstream.totalRegistros(), upstream.totalPaginas(), upstream.ultimaPagina());
    }

    private static String truncar(String texto, int tamanho) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= tamanho ? texto : texto.substring(0, tamanho);
    }

    private static Instant maiorData(List<Instant> datas, Instant cursorAnterior) {
        return datas.stream().filter(Objects::nonNull).max(Instant::compareTo).orElse(cursorAnterior);
    }
}
