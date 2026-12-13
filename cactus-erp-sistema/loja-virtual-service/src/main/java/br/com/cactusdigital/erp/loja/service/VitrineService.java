package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.CategoriaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.LojaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ValorAtributoResponse;
import br.com.cactusdigital.erp.loja.dto.VarianteVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
    private final CategoriaLojaRepository categoriaRepository;
    private final ProdutoLojaRepository produtoRepository;

    @Transactional(readOnly = true)
    public LojaVitrineResponse loja(String subdominio) {
        Loja loja = buscarLoja(subdominio);
        return new LojaVitrineResponse(loja.getId(), loja.getNome(), loja.getSubdominio(), loja.getEmailContato(), loja.getTelefone());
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
    public Page<ProdutoVitrineResponse> produtos(String subdominio, Long categoriaId, String busca, Pageable pageable) {
        Loja loja = buscarLoja(subdominio);
        String nomeLike = busca == null || busca.isBlank() ? null : "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
        Page<ProdutoLoja> pagina = produtoRepository.buscarParaVitrine(loja.getId(), Situacao.ATIVO, categoriaId, nomeLike, pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ProdutoLoja::getId, produtoRepository::buscarComVariantes, this::paraVitrine);
    }

    @Transactional(readOnly = true)
    public ProdutoVitrineResponse produto(String subdominio, Long produtoId) {
        Loja loja = buscarLoja(subdominio);
        return produtoRepository.findByIdAndLojaIdAndSituacao(produtoId, loja.getId(), Situacao.ATIVO)
                .map(this::paraVitrine)
                .orElseThrow(() -> NotFoundException.of("Produto da loja", produtoId));
    }

    private Loja buscarLoja(String subdominio) {
        return lojaRepository
                .findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }

    private ProdutoVitrineResponse paraVitrine(ProdutoLoja produto) {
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
                aPartirDe, variantes.stream().anyMatch(VarianteVitrineResponse::disponivel), variantes);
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
