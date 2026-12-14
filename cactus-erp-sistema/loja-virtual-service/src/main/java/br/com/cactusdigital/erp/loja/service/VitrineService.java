package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.CategoriaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.LojaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ValorAtributoResponse;
import br.com.cactusdigital.erp.loja.dto.VarianteVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.ImagemProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura pública do catálogo para o storefront (comprador anônimo): resolve a loja pelo subdomínio e só expõe loja
 * ativa com assinatura ativa, produtos/categorias/variantes ativos e um subconjunto dos campos (sem dados fiscais
 * nem quantidades de estoque).
 */
@Service
@RequiredArgsConstructor
public class VitrineService {

    private final LojaRepository lojaRepository;
    private final br.com.cactusdigital.erp.loja.repository.VitrineBusca busca;
    private final CategoriaLojaRepository categoriaRepository;
    private final ProdutoLojaRepository produtoRepository;
    private final ImagemProdutoLojaRepository imagemRepository;
    private final ImagemProdutoService imagemService;
    private final LogoLojaService logoService;
    private final CupomService cupomService;
    private final br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository avaliacaoRepository;

    @Transactional(readOnly = true)
    public LojaVitrineResponse loja(String subdominio) {
        Loja loja = buscarLoja(subdominio);
        return new LojaVitrineResponse(loja.getId(), loja.getNome(), loja.getSubdominio(), loja.getEmailContato(), loja.getTelefone(),
                loja.getCorPrimaria(), loja.getLogoChave());
    }

    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.loja.dto.PromocaoVitrineResponse> promocoes(String subdominio) {
        return cupomService.promocoesAtivas(buscarLoja(subdominio).getId());
    }

    @Transactional(readOnly = true)
    public List<CategoriaVitrineResponse> categorias(String subdominio) {
        Loja loja = buscarLoja(subdominio);
        return categoriaRepository.findByLojaIdAndSituacaoOrderByOrdemAscNomeAsc(loja.getId(), Situacao.ATIVO).stream()
                .map(c -> new CategoriaVitrineResponse(
                        c.getId(), c.getCategoriaPai() != null ? c.getCategoriaPai().getId() : null, c.getNome(), c.getOrdem()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProdutoVitrineResponse> produtos(String subdominio, FiltroVitrine filtro, Pageable pageable) {
        Loja loja = buscarLoja(subdominio);
        Page<ProdutoLoja> pagina = busca.buscar(loja.getId(), filtro, pageable);
        // Uma consulta só para as imagens da página inteira.
        Map<Long, List<Long>> imagens = imagensDe(pagina.getContent().stream().map(ProdutoLoja::getId).toList());
        var notas = notasDe(pagina.getContent().stream().map(ProdutoLoja::getId).toList());
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ProdutoLoja::getId, produtoRepository::buscarComVariantes,
                p -> paraVitrine(p, imagens.getOrDefault(p.getId(), List.of()), notas.get(p.getId())));
    }

    @Transactional(readOnly = true)
    public FacetasVitrineResponse facetas(String subdominio, FiltroVitrine filtro) {
        return busca.facetas(buscarLoja(subdominio).getId(), filtro);
    }

    @Transactional(readOnly = true)
    public ProdutoVitrineResponse produto(String subdominio, Long produtoId) {
        Loja loja = buscarLoja(subdominio);
        return produtoRepository.findByIdAndLojaIdAndSituacao(produtoId, loja.getId(), Situacao.ATIVO)
                .map(p -> paraVitrine(p, imagensDe(List.of(p.getId())).getOrDefault(p.getId(), List.of()),
                        notasDe(List.of(p.getId())).get(p.getId())))
                .orElseThrow(() -> NotFoundException.of("Produto da loja", produtoId));
    }

    /** Arquivo de uma imagem, só se for de produto ativo da loja do subdomínio. */
    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo imagem(String subdominio, Long imagemId) {
        Loja loja = buscarLoja(subdominio);
        return imagemRepository.findById(imagemId)
                .filter(i -> produtoRepository
                        .findByIdAndLojaIdAndSituacao(i.getProdutoLojaId(), loja.getId(), Situacao.ATIVO)
                        .isPresent())
                .map(imagemService::conteudoDe)
                .orElseThrow(() -> NotFoundException.of("Imagem", imagemId));
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo logo(String subdominio) {
        return logoService.conteudoDe(buscarLoja(subdominio));
    }

    private Map<Long, List<Long>> imagensDe(List<Long> produtoIds) {
        if (produtoIds.isEmpty()) {
            return Map.of();
        }
        return imagemRepository.findByProdutoLojaIdInOrderByOrdemAscIdAsc(produtoIds).stream()
                .collect(Collectors.groupingBy(ImagemProdutoLoja::getProdutoLojaId,
                        Collectors.mapping(ImagemProdutoLoja::getId, Collectors.toList())));
    }

    private Map<Long, br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository.Resumo> notasDe(List<Long> produtoIds) {
        if (produtoIds.isEmpty()) {
            return Map.of();
        }
        return avaliacaoRepository.resumir(produtoIds).stream()
                .collect(Collectors.toMap(r -> r.produtoId(), r -> r));
    }

    private Loja buscarLoja(String subdominio) {
        return lojaRepository
                .findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }

    private ProdutoVitrineResponse paraVitrine(
            ProdutoLoja produto, List<Long> imagens, br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository.Resumo nota) {
        List<VarianteVitrineResponse> variantes = produto.getVariantes().stream()
                .filter(v -> v.getSituacao() == Situacao.ATIVO)
                .map(this::paraVitrine)
                .toList();
        BigDecimal aPartirDe = variantes.stream()
                .map(v -> v.precoPromocional() != null ? v.precoPromocional() : v.precoVenda())
                .min(Comparator.naturalOrder()).orElse(null);
        return new ProdutoVitrineResponse(
                produto.getId(),
                produto.getCategoriaLoja().getId(), produto.getCategoriaLoja().getNome(),
                produto.getNome(), produto.getDescricao(), produto.getMarca(),
                aPartirDe, variantes.stream().anyMatch(VarianteVitrineResponse::disponivel), variantes, imagens,
                nota == null ? null : nota.media(), nota == null ? 0 : nota.total());
    }

    private VarianteVitrineResponse paraVitrine(VarianteProdutoLoja v) {
        List<ValorAtributoResponse> atributos = v.getValoresAtributos().stream()
                .map(a -> new ValorAtributoResponse(
                        a.getAtributoCategoria().getId(), a.getAtributoCategoria().getNome(), a.getValor()))
                .toList();
        return new VarianteVitrineResponse(v.getId(), v.getSku(), v.getPrecoVenda(), v.getPrecoPromocional(), v.getPesoKg(),
                v.getEstoqueDisponivel().signum() > 0, atributos);
    }
}
