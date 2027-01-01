package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.AvaliacaoResponse;
import br.com.cactusdigital.erp.loja.dto.AvaliacaoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.AvaliacoesResumoResponse;
import br.com.cactusdigital.erp.loja.entity.AvaliacaoProduto;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository;
import br.com.cactusdigital.erp.loja.repository.ClienteLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Só avalia quem recebeu o produto; publica na hora, salvo se a loja exigir aprovação antes. */
@Service
@RequiredArgsConstructor
public class AvaliacaoService {

    private final AvaliacaoProdutoRepository repository;
    private final VarianteProdutoLojaRepository varianteRepository;
    private final ProdutoLojaRepository produtoRepository;
    private final ClienteLojaRepository clienteRepository;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;
    private final ConfiguracaoLojaService configuracaoService;

    /** Chamado pela conta do comprador, que já conferiu que o pedido é dele. */
    @Transactional
    void avaliar(Pedido pedido, Long produtoId, int nota, String comentario) {
        Long cliente = pedido.getClienteLoja().getId();
        boolean comprado = pedido.getSituacao() == SituacaoPedido.ENTREGUE
                && produtoRepository.existsById(produtoId)
                && varianteRepository.produtosDasVariantes(
                                pedido.getItens().stream().map(ItemPedido::getVarianteProdutoLojaId).toList())
                        .stream().anyMatch(par -> produtoId.equals(par[1]));
        if (!comprado || repository.existsByClienteLojaIdAndProdutoLojaId(cliente, produtoId)) {
            throw new BusinessException(LojaVirtualErrorCode.AVALIACAO_NAO_PERMITIDA);
        }
        boolean exigeAprovacao = configuracaoService.da(pedido.getLojaId()).isAvaliacaoExigeAprovacao();
        repository.save(AvaliacaoProduto.builder()
                .oculta(exigeAprovacao)
                .aguardandoAprovacao(exigeAprovacao)
                .lojaId(pedido.getLojaId())
                .produtoLojaId(produtoId)
                .clienteLojaId(cliente)
                .pedidoId(pedido.getId())
                .nota(nota)
                .comentario(vazioParaNulo(comentario))
                .build());
    }

    /** Ordem: RECENTES (padrão), MELHORES, PIORES. {@code nota} filtra por uma nota exata (1..5). */
    @Transactional(readOnly = true)
    public Page<AvaliacaoVitrineResponse> daVitrine(String subdominio, Long produtoId, Integer nota, String ordem, Pageable pageable) {
        publicado(subdominio, produtoId);
        Sort sort = switch (ordem == null ? "RECENTES" : ordem.toUpperCase(Locale.ROOT)) {
            case "MELHORES" -> Sort.by(Sort.Direction.DESC, "nota").and(Sort.by(Sort.Direction.DESC, "id"));
            case "PIORES" -> Sort.by(Sort.Direction.ASC, "nota").and(Sort.by(Sort.Direction.DESC, "id"));
            default -> Sort.by(Sort.Direction.DESC, "id");
        };
        PageRequest pagina = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 50), sort);
        Page<AvaliacaoProduto> avaliacoes = nota == null
                ? repository.findByProdutoLojaIdAndOcultaFalse(produtoId, pagina)
                : repository.findByProdutoLojaIdAndOcultaFalseAndNota(produtoId, nota, pagina);
        // Primeiro nome de todos os autores numa consulta só.
        var nomes = clienteRepository.findAllById(avaliacoes.getContent().stream().map(AvaliacaoProduto::getClienteLojaId).distinct().toList())
                .stream().collect(java.util.stream.Collectors.toMap(c -> c.getId(), c -> c.getNome().trim().split("\\s+")[0]));
        return avaliacoes.map(a -> new AvaliacaoVitrineResponse(nomes.getOrDefault(a.getClienteLojaId(), "Comprador"), a.getNota(),
                a.getComentario(), a.getResposta(), a.getDataCriacao()));
    }

    @Transactional(readOnly = true)
    public AvaliacoesResumoResponse resumo(String subdominio, Long produtoId) {
        publicado(subdominio, produtoId);
        java.util.Map<Integer, Long> distribuicao = new java.util.LinkedHashMap<>();
        for (int n = 5; n >= 1; n--) {
            distribuicao.put(n, 0L);
        }
        long total = 0;
        long soma = 0;
        for (Object[] linha : repository.distribuicao(produtoId)) {
            int n = ((Number) linha[0]).intValue();
            long q = ((Number) linha[1]).longValue();
            distribuicao.put(n, q);
            total += q;
            soma += n * q;
        }
        return new AvaliacoesResumoResponse(total == 0 ? null : Math.round(soma * 10.0 / total) / 10.0, total, distribuicao);
    }

    private void publicado(String subdominio, Long produtoId) {
        Loja loja = lojaRepository
                .findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
        produtoRepository.findByIdAndLojaIdAndSituacao(produtoId, loja.getId(), Situacao.ATIVO)
                .orElseThrow(() -> NotFoundException.of("Produto da loja", produtoId));
    }

    @Transactional(readOnly = true)
    public Page<AvaliacaoResponse> listar(Long lojaId, Pageable pageable) {
        Long loja = escopo.resolver(lojaId);
        return (loja == null ? repository.findAll(pageable) : repository.findByLojaId(loja, pageable)).map(this::paraResposta);
    }

    @Transactional
    public AvaliacaoResponse moderar(Long id, boolean oculta, String resposta) {
        AvaliacaoProduto a = repository.findById(id).orElseThrow(() -> NotFoundException.of("Avaliação", id));
        escopo.exigir(a.getLojaId());
        a.setOculta(oculta);
        a.setAguardandoAprovacao(false);
        a.setResposta(vazioParaNulo(resposta));
        return paraResposta(a);
    }

    private AvaliacaoResponse paraResposta(AvaliacaoProduto a) {
        return new AvaliacaoResponse(a.getId(), a.getLojaId(), a.getProdutoLojaId(),
                produtoRepository.findById(a.getProdutoLojaId()).map(p -> p.getNome()).orElse("—"),
                clienteRepository.findById(a.getClienteLojaId()).map(c -> c.getNome()).orElse("—"),
                a.getPedidoId(), a.getNota(), a.getComentario(), a.isOculta(), a.getResposta(), a.getDataCriacao(),
                a.isAguardandoAprovacao());
    }

    private String primeiroNome(Long clienteId) {
        return clienteRepository.findById(clienteId).map(c -> c.getNome().trim().split("\\s+")[0]).orElse("Comprador");
    }

    private static String vazioParaNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
