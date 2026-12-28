package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.SugestoesBuscaResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.VitrineBusca;
import br.com.cactusdigital.erp.loja.repository.VitrineEstatisticas;
import br.com.cactusdigital.erp.loja.repository.VitrineSugestoes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Descoberta na vitrine: autocomplete, relacionados, "quem comprou também comprou" e mais vendidos. */
@Service
@RequiredArgsConstructor
public class VitrineDescobertaService {

    static final int MINIMO_CARACTERES = 2;
    static final int MAX_ITENS = 24;

    private final VitrineService vitrine;
    private final VitrineBusca busca;
    private final VitrineSugestoes sugestoes;
    private final VitrineEstatisticas estatisticas;
    private final VitrineProdutoAssembler assembler;
    private final ProdutoLojaRepository produtoRepository;
    private final br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository varianteRepository;

    @Transactional(readOnly = true)
    public SugestoesBuscaResponse sugerir(String subdominio, String termo) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        String q = termo == null ? "" : termo.trim();
        if (q.codePointCount(0, q.length()) < MINIMO_CARACTERES) {
            return new SugestoesBuscaResponse(q, List.of(), List.of(), List.of());
        }
        var produtos = assembler.montar(loja, busca.buscar(loja.getId(), filtro(null, q, FiltroVitrine.Ordem.RELEVANCIA), PageRequest.of(0, 6)))
                .getContent().stream()
                .map(p -> new SugestoesBuscaResponse.Produto(p.id(), p.nome(), p.marca(), p.categoriaNome(), p.precoAPartirDe(), p.imagemPrincipalId()))
                .toList();
        return new SugestoesBuscaResponse(q, produtos, sugestoes.categorias(loja.getId(), q, 4), sugestoes.marcas(loja.getId(), q, 4));
    }

    /** Mesma categoria (e subcategorias) por mais vendidos; se faltar, completa com a mesma marca. */
    @Transactional(readOnly = true)
    public List<ProdutoVitrineResponse> relacionados(String subdominio, Long produtoId, int limite) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        ProdutoLoja produto = ativo(loja, produtoId);
        int n = limitar(limite);
        List<ProdutoLoja> lista = new ArrayList<>(busca.buscar(loja.getId(),
                filtro(List.of(produto.getCategoriaLoja().getId()), null, FiltroVitrine.Ordem.MAIS_VENDIDOS), PageRequest.of(0, n + 1))
                .getContent().stream().filter(p -> !p.getId().equals(produtoId)).limit(n).toList());
        if (lista.size() < n && produto.getMarca() != null) {
            var jaTem = lista.stream().map(ProdutoLoja::getId).collect(Collectors.toSet());
            FiltroVitrine porMarca = new FiltroVitrine(null, null, null, null, false, Map.of(), FiltroVitrine.Ordem.MAIS_VENDIDOS,
                    List.of(produto.getMarca()), null, false, false);
            busca.buscar(loja.getId(), porMarca, PageRequest.of(0, n + lista.size() + 1)).getContent().stream()
                    .filter(p -> !p.getId().equals(produtoId) && !jaTem.contains(p.getId())).limit(n - lista.size())
                    .forEach(lista::add);
        }
        return assembler.montar(loja, lista);
    }

    /** Produtos que aparecem nos mesmos pedidos; sem histórico de compra, cai nos relacionados. */
    @Transactional(readOnly = true)
    public List<ProdutoVitrineResponse> quemComprouTambem(String subdominio, Long produtoId, int limite) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        ativo(loja, produtoId);
        int n = limitar(limite);
        List<Long> ids = estatisticas.compradosJunto(loja.getId(), List.of(produtoId), n);
        if (ids.isEmpty()) {
            return relacionados(subdominio, produtoId, n);
        }
        Map<Long, ProdutoLoja> porId = produtoRepository.buscarComVariantes(ids).stream()
                .collect(Collectors.toMap(ProdutoLoja::getId, Function.identity()));
        return assembler.montar(loja, ids.stream().map(porId::get).filter(java.util.Objects::nonNull).toList());
    }

    /**
     * "Leve também" do carrinho: o que sai nos mesmos pedidos dos itens, completado pelos mais vendidos. Só produto
     * disponível e que ainda não está no carrinho.
     */
    @Transactional(readOnly = true)
    public List<ProdutoVitrineResponse> levaTambem(String subdominio, List<Long> varianteIds, int limite) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        int n = limitar(limite);
        Set<Long> noCarrinho = varianteRepository.findAllById(varianteIds.stream().limit(50).toList()).stream()
                .map(v -> v.getProdutoLoja().getId()).collect(Collectors.toSet());
        if (noCarrinho.isEmpty()) {
            return List.of();
        }
        List<Long> juntos = estatisticas.compradosJunto(loja.getId(), noCarrinho, MAX_ITENS);
        Map<Long, ProdutoLoja> porId = juntos.isEmpty() ? Map.of() : produtoRepository.buscarComVariantes(juntos).stream()
                .collect(Collectors.toMap(ProdutoLoja::getId, Function.identity()));
        Map<Long, ProdutoLoja> candidatos = new LinkedHashMap<>();
        juntos.stream().map(porId::get).filter(java.util.Objects::nonNull).forEach(p -> candidatos.put(p.getId(), p));
        FiltroVitrine disponiveis = new FiltroVitrine(null, null, null, null, true, Map.of(), FiltroVitrine.Ordem.MAIS_VENDIDOS,
                List.of(), null, false, false);
        busca.buscar(loja.getId(), disponiveis, PageRequest.of(0, n + noCarrinho.size() + candidatos.size())).getContent()
                .stream().filter(p -> !noCarrinho.contains(p.getId())).forEach(p -> candidatos.putIfAbsent(p.getId(), p));
        return assembler.montar(loja, List.copyOf(candidatos.values())).stream()
                .filter(ProdutoVitrineResponse::disponivel).limit(n).toList();
    }

    /** Mais vendidos da loja, ou de uma categoria (com subcategorias). */
    @Transactional(readOnly = true)
    public List<ProdutoVitrineResponse> maisVendidos(String subdominio, Long categoriaId, int limite) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        var filtro = filtro(categoriaId == null ? null : List.of(categoriaId), null, FiltroVitrine.Ordem.MAIS_VENDIDOS);
        return assembler.montar(loja, busca.buscar(loja.getId(), filtro, PageRequest.of(0, limitar(limite))).getContent());
    }

    private ProdutoLoja ativo(Loja loja, Long produtoId) {
        return produtoRepository.findByIdAndLojaIdAndSituacao(produtoId, loja.getId(), Situacao.ATIVO)
                .orElseThrow(() -> NotFoundException.of("Produto da loja", produtoId));
    }

    private static int limitar(int limite) {
        return Math.max(1, Math.min(limite, MAX_ITENS));
    }

    private static FiltroVitrine filtro(List<Long> categorias, String busca, FiltroVitrine.Ordem ordem) {
        return new FiltroVitrine(categorias, busca, null, null, false, new LinkedHashMap<>(), ordem, List.of(), null, false, false);
    }
}
