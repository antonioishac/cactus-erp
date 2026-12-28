package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ValorAtributoResponse;
import br.com.cactusdigital.erp.loja.dto.VarianteVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.ImagemProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository;
import br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.VitrineEstatisticas;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * Monta o item de vitrine (preço de/por, desconto, nota, vendidos, cores, selos) com as consultas em lote da página
 * inteira: imagens, notas e vendidos vêm de uma consulta cada, nunca uma por produto.
 */
@Component
@RequiredArgsConstructor
public class VitrineProdutoAssembler {

    static final Duration JANELA_NOVO = Duration.ofDays(30);
    private static final int MAX_VALORES_RESUMO = 8;

    private final ProdutoLojaRepository produtoRepository;
    private final OfertaService ofertaService;
    private final ImagemProdutoLojaRepository imagemRepository;
    private final AvaliacaoProdutoRepository avaliacaoRepository;
    private final VitrineEstatisticas estatisticas;

    public Page<ProdutoVitrineResponse> montar(Loja loja, Page<ProdutoLoja> pagina) {
        Contexto ctx = contexto(loja, pagina.getContent());
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ProdutoLoja::getId, produtoRepository::buscarComVariantes, p -> montar(p, ctx));
    }

    /** Mesma ordem da lista de entrada. */
    public List<ProdutoVitrineResponse> montar(Loja loja, List<ProdutoLoja> produtos) {
        return montar(loja, new PageImpl<>(produtos, Pageable.unpaged(), produtos.size())).getContent();
    }

    private Contexto contexto(Loja loja, List<ProdutoLoja> produtos) {
        List<Long> ids = produtos.stream().map(ProdutoLoja::getId).toList();
        if (ids.isEmpty()) {
            return new Contexto(Map.of(), Map.of(), Map.of(), loja.getFreteGratisAcima(), List.of());
        }
        Map<Long, List<Long>> imagens = imagemRepository.findByProdutoLojaIdInOrderByOrdemAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(ImagemProdutoLoja::getProdutoLojaId,
                        Collectors.mapping(ImagemProdutoLoja::getId, Collectors.toList())));
        Map<Long, AvaliacaoProdutoRepository.Resumo> notas = avaliacaoRepository.resumir(ids).stream()
                .collect(Collectors.toMap(AvaliacaoProdutoRepository.Resumo::produtoId, r -> r));
        return new Contexto(imagens, notas, estatisticas.vendidos(ids), loja.getFreteGratisAcima(),
                ofertaService.horariosVigentes(loja.getId()));
    }

    private record Contexto(Map<Long, List<Long>> imagens, Map<Long, AvaliacaoProdutoRepository.Resumo> notas,
            Map<Long, Long> vendidos, BigDecimal limiteFreteGratis, List<OfertaLoja> horarios) {
    }

    private ProdutoVitrineResponse montar(ProdutoLoja produto, Contexto ctx) {
        List<VarianteProdutoLoja> ativas = produto.getVariantes().stream()
                .filter(v -> v.getSituacao() == Situacao.ATIVO).toList();
        List<VarianteVitrineResponse> variantes = ativas.stream().map(v -> paraVitrine(v, ctx.horarios())).toList();
        VarianteProdutoLoja maisBarata = ativas.stream().min(Comparator.comparing((VarianteProdutoLoja v) -> ofertaService.preco(v, ctx.horarios()))).orElse(null);
        BigDecimal aPartirDe = maisBarata == null ? null : ofertaService.preco(maisBarata, ctx.horarios());
        boolean promocao = maisBarata != null && aPartirDe.compareTo(maisBarata.getPrecoVenda()) < 0;
        BigDecimal precoDe = promocao ? maisBarata.getPrecoVenda() : null;
        int desconto = promocao ? BigDecimal.ONE.subtract(aPartirDe.divide(precoDe, 6, RoundingMode.HALF_UP))
                .multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).intValue() : 0;
        var nota = ctx.notas().get(produto.getId());
        List<Long> imagens = ctx.imagens().getOrDefault(produto.getId(), List.of());
        Map<String, List<String>> resumo = resumoAtributos(ativas);
        boolean novo = produto.getDataCriacao() != null
                && produto.getDataCriacao().isAfter(Instant.now().minus(JANELA_NOVO));
        boolean frete = aPartirDe != null && ctx.limiteFreteGratis() != null && aPartirDe.compareTo(ctx.limiteFreteGratis()) >= 0;
        return new ProdutoVitrineResponse(
                produto.getId(), produto.getCategoriaLoja().getId(), produto.getCategoriaLoja().getNome(),
                produto.getNome(), produto.getDescricao(), produto.getMarca(),
                aPartirDe, variantes.stream().anyMatch(VarianteVitrineResponse::disponivel), variantes, imagens,
                nota == null ? null : nota.media(), nota == null ? 0 : nota.total(),
                precoDe, desconto, promocao, novo, frete, ctx.vendidos().getOrDefault(produto.getId(), 0L),
                imagens.isEmpty() ? null : imagens.get(0), resumo.entrySet().stream()
                        .filter(e -> e.getKey().equalsIgnoreCase("cor") || e.getKey().equalsIgnoreCase("cores"))
                        .flatMap(e -> e.getValue().stream()).toList(),
                resumo);
    }

    private static Map<String, List<String>> resumoAtributos(List<VarianteProdutoLoja> variantes) {
        Map<String, LinkedHashSet<String>> porNome = new LinkedHashMap<>();
        for (VarianteProdutoLoja v : variantes) {
            for (var a : v.getValoresAtributos()) {
                porNome.computeIfAbsent(a.getAtributoCategoria().getNome(), k -> new LinkedHashSet<>()).add(a.getValor());
            }
        }
        Map<String, List<String>> resumo = new LinkedHashMap<>();
        porNome.forEach((nome, valores) -> resumo.put(nome, valores.stream().limit(MAX_VALORES_RESUMO).toList()));
        return resumo;
    }

    private VarianteVitrineResponse paraVitrine(VarianteProdutoLoja v, List<OfertaLoja> horarios) {
        List<ValorAtributoResponse> atributos = v.getValoresAtributos().stream()
                .map(a -> new ValorAtributoResponse(
                        a.getAtributoCategoria().getId(), a.getAtributoCategoria().getNome(), a.getValor()))
                .toList();
        return new VarianteVitrineResponse(v.getId(), v.getSku(), v.getPrecoVenda(), ofertaService.promocional(v, horarios), v.getPesoKg(),
                v.getEstoqueDisponivel().signum() > 0, atributos);
    }
}
