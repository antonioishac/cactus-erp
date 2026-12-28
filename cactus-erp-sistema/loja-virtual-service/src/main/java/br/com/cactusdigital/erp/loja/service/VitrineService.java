package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.CategoriaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import br.com.cactusdigital.erp.loja.dto.LojaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.VitrineBusca;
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

    private final FuncionamentoService funcionamentoService;
    private final EntregaService entregaService;
    private final ConfiguracaoLojaService configuracaoService;
    private final OpcaoProdutoService opcaoService;
    private final br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository produtoLojaRepository;
    private final LojaRepository lojaRepository;
    private final VitrineBusca busca;
    private final CategoriaLojaRepository categoriaRepository;
    private final ProdutoLojaRepository produtoRepository;
    private final ImagemProdutoLojaRepository imagemRepository;
    private final ImagemProdutoService imagemService;
    private final LogoLojaService logoService;
    private final CupomService cupomService;
    private final OfertaService ofertaService;
    private final VitrineProdutoAssembler assembler;
    private final ConfigPagamentoService configPagamentoService;

    @Transactional(readOnly = true)
    public LojaVitrineResponse loja(String subdominio) {
        Loja loja = lojaAtiva(subdominio);
        var pagamento = configPagamentoService.da(loja.getId());
        var funcionamento = funcionamentoService.estado(loja.getId());
        return new LojaVitrineResponse(loja.getId(), loja.getNome(), loja.getSubdominio(), loja.getEmailContato(), loja.getTelefone(),
                loja.getCorPrimaria(), loja.getLogoChave(), pagamento.getParcelasSemJuros(), pagamento.getParcelasMax(),
                pagamento.getParcelaMinima(), funcionamento.aberta(), funcionamento.turnos(), funcionamento.proximaAbertura(),
                entregaService.da(loja.getId()), configuracaoService.da(loja.getId()).isRetiradaAtiva(),
                pagamento.isNaEntregaAtivo());
    }

    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.loja.dto.GrupoOpcaoDto> opcoes(String subdominio, Long produtoId) {
        Loja loja = lojaAtiva(subdominio);
        produtoLojaRepository.findById(produtoId)
                .filter(p -> p.getLojaId().equals(loja.getId()) && p.getSituacao() == Situacao.ATIVO)
                .orElseThrow(() -> br.com.cactusdigital.erp.common.exception.NotFoundException.of("Produto", produtoId));
        return opcaoService.publicas(produtoId);
    }

    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.loja.dto.PromocaoVitrineResponse> promocoes(String subdominio) {
        return cupomService.promocoesAtivas(lojaAtiva(subdominio).getId());
    }

    @Transactional(readOnly = true)
    public List<br.com.cactusdigital.erp.loja.dto.OfertaDtos.Vitrine> ofertas(String subdominio) {
        return ofertaService.vitrine(lojaAtiva(subdominio).getId());
    }

    @Transactional(readOnly = true)
    public List<CategoriaVitrineResponse> categorias(String subdominio) {
        Loja loja = lojaAtiva(subdominio);
        return categoriaRepository.findByLojaIdAndSituacaoOrderByOrdemAscNomeAsc(loja.getId(), Situacao.ATIVO).stream()
                .map(c -> new CategoriaVitrineResponse(
                        c.getId(), c.getCategoriaPai() != null ? c.getCategoriaPai().getId() : null, c.getNome(), c.getOrdem()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProdutoVitrineResponse> produtos(String subdominio, FiltroVitrine filtro, Pageable pageable) {
        Loja loja = lojaAtiva(subdominio);
        return assembler.montar(loja, busca.buscar(loja.getId(), filtro, pageable));
    }

    @Transactional(readOnly = true)
    public FacetasVitrineResponse facetas(String subdominio, FiltroVitrine filtro) {
        return busca.facetas(lojaAtiva(subdominio).getId(), filtro);
    }

    @Transactional(readOnly = true)
    public ProdutoVitrineResponse produto(String subdominio, Long produtoId) {
        Loja loja = lojaAtiva(subdominio);
        return produtoRepository.findByIdAndLojaIdAndSituacao(produtoId, loja.getId(), Situacao.ATIVO)
                .map(p -> assembler.montar(loja, List.of(p)).get(0))
                .orElseThrow(() -> NotFoundException.of("Produto da loja", produtoId));
    }

    /** Arquivo de uma imagem, só se for de produto ativo da loja do subdomínio. */
    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo imagem(String subdominio, Long imagemId) {
        Loja loja = lojaAtiva(subdominio);
        return imagemRepository.findById(imagemId)
                .filter(i -> produtoRepository
                        .findByIdAndLojaIdAndSituacao(i.getProdutoLojaId(), loja.getId(), Situacao.ATIVO)
                        .isPresent())
                .map(imagemService::conteudoDe)
                .orElseThrow(() -> NotFoundException.of("Imagem", imagemId));
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo logo(String subdominio) {
        return logoService.conteudoDe(lojaAtiva(subdominio));
    }

    /** Loja ativa com assinatura ativa do subdomínio; senão 404 (não revela se existe suspensa). */
    public Loja lojaAtiva(String subdominio) {
        return lojaRepository
                .findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }
}
