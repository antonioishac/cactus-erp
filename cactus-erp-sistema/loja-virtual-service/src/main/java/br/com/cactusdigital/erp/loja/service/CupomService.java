package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.CupomRequest;
import br.com.cactusdigital.erp.loja.dto.CupomResponse;
import br.com.cactusdigital.erp.loja.dto.PromocaoVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.CupomLoja;
import br.com.cactusdigital.erp.loja.entity.TipoCupom;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.CupomLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de cupons (staff) e resgate no checkout (comprador, via {@code CarrinhoService}). */
@Service
@RequiredArgsConstructor
public class CupomService {

    private final CupomLojaRepository repository;
    private final br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository categoriaRepository;
    private final br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository produtoRepository;
    private final br.com.cactusdigital.erp.loja.config.EscopoLoja escopo;

    @org.springframework.beans.factory.annotation.Value("${cactus.loja.devolucao.vale-validade-dias:90}")
    private int valeValidadeDias;

    @Transactional(readOnly = true)
    public Page<CupomResponse> listar(Long lojaId, Pageable pageable) {
        lojaId = escopo.resolver(lojaId);
        Page<CupomLoja> pagina = lojaId != null ? repository.findByLojaId(lojaId, pageable) : repository.findAll(pageable);
        return pagina.map(this::paraResposta);
    }

    @Transactional
    public CupomResponse criar(CupomRequest request) {
        escopo.exigir(request.lojaId());
        String codigo = request.codigo().toUpperCase(Locale.ROOT);
        if (repository.existsByLojaIdAndCodigo(request.lojaId(), codigo)) {
            throw new ConflictException(LojaVirtualErrorCode.CUPOM_CODIGO_JA_UTILIZADO);
        }
        if (request.tipo() == TipoCupom.FRETE_GRATIS) {
            if (request.categoriaLojaId() != null || request.produtoLojaId() != null) {
                throw new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO, "Cupom de frete grátis vale para o pedido todo: não informe produto nem categoria.");
            }
        } else if (request.valor().compareTo(new BigDecimal("0.01")) < 0) {
            throw new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO, "Informe um valor maior que zero.");
        }
        if (request.tipo() == TipoCupom.PERCENTUAL && request.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessException(LojaVirtualErrorCode.CUPOM_PERCENTUAL_INVALIDO);
        }
        if (request.categoriaLojaId() != null && !categoriaRepository.findById(request.categoriaLojaId())
                .filter(c -> c.getLojaId().equals(request.lojaId())).isPresent()) {
            throw NotFoundException.of("Categoria", request.categoriaLojaId());
        }
        if (request.produtoLojaId() != null && !produtoRepository.findById(request.produtoLojaId())
                .filter(p -> p.getLojaId().equals(request.lojaId())).isPresent()) {
            throw NotFoundException.of("Produto", request.produtoLojaId());
        }
        return paraResposta(repository.save(CupomLoja.builder()
                .lojaId(request.lojaId()).codigo(codigo).tipo(request.tipo())
                .valor(request.tipo() == TipoCupom.FRETE_GRATIS ? BigDecimal.ZERO.setScale(2) : request.valor())
                .valorMinimo(request.valorMinimo()).validoAte(request.validoAte()).usosMaximos(request.usosMaximos())
                .automatico(Boolean.TRUE.equals(request.automatico())).categoriaLojaId(request.categoriaLojaId()).produtoLojaId(request.produtoLojaId())
                .build()));
    }

    /** Vale-troca: cupom de valor fixo, uso único, com código aleatório e prazo de {@code vale-validade-dias} (90). */
    @Transactional
    public String criarVale(Long lojaId, BigDecimal valor) {
        String codigo;
        do {
            codigo = "VALE-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        } while (repository.existsByLojaIdAndCodigo(lojaId, codigo));
        repository.save(CupomLoja.builder()
                .lojaId(lojaId).codigo(codigo).tipo(TipoCupom.VALOR_FIXO).valor(valor)
                .validoAte(java.time.LocalDate.now().plusDays(valeValidadeDias)).usosMaximos(1)
                .build());
        return codigo;
    }

    @Transactional
    public CupomResponse alterarSituacao(Long id, Situacao situacao) {
        CupomLoja cupom = repository.findById(id).orElseThrow(() -> NotFoundException.of("Cupom", id));
        escopo.exigir(cupom.getLojaId());
        cupom.setSituacao(situacao);
        return paraResposta(cupom);
    }

    /**
     * Vantagem do pedido, sem acumular: o cupom informado ou a melhor promoção automática, o que der mais ao comprador
     * (desconto nos itens, ou o valor do {@code frete} no caso de FRETE_GRATIS).
     * Cupom informado e inválido (inexistente, inativo, vencido, esgotado, abaixo do mínimo) → 422 e nada é consumido.
     * Consome um uso só do escolhido, com as linhas travadas e dentro da transação do checkout.
     */
    @Transactional
    public Optional<Resgate> aplicar(Long lojaId, String codigoInformado, BigDecimal subtotal,
                                     java.util.Map<Long, BigDecimal> subtotalPorCategoria,
                                     java.util.Map<Long, BigDecimal> subtotalPorProduto, BigDecimal frete) {
        LocalDate hoje = LocalDate.now();
        // Promoções travadas antes do cupom digitado: mesma ordem em todo checkout.
        CupomLoja escolhido = repository.promocoesParaAtualizar(lojaId).stream()
                .filter(c -> c.valePara(c.base(subtotal, subtotalPorCategoria, subtotalPorProduto), hoje))
                .max(Comparator.comparing((CupomLoja c) -> c.beneficio(c.base(subtotal, subtotalPorCategoria, subtotalPorProduto), frete)))
                .orElse(null);
        if (codigoInformado != null && !codigoInformado.isBlank()) {
            CupomLoja informado = repository.buscarParaAtualizar(lojaId, codigoInformado.trim().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO, "Cupom não encontrado: confira o código digitado."));
            informado.motivoRecusa(subtotal, subtotalPorCategoria, subtotalPorProduto, hoje).ifPresent(motivo -> {
                throw new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO, motivo);
            });
            if (escolhido == null || informado.beneficio(informado.base(subtotal, subtotalPorCategoria, subtotalPorProduto), frete)
                    .compareTo(escolhido.beneficio(escolhido.base(subtotal, subtotalPorCategoria, subtotalPorProduto), frete)) >= 0) {
                escolhido = informado;
            }
        }
        if (escolhido == null || (escolhido.isFreteGratis() && frete.signum() <= 0)) {
            // Frete grátis sem frete a abater (retirada, ou já grátis por valor): não gasta um uso do cupom.
            return Optional.empty();
        }
        escolhido.setUsosRealizados(escolhido.getUsosRealizados() + 1);
        return Optional.of(new Resgate(escolhido.getCodigo(), escolhido.calcularDesconto(escolhido.base(subtotal, subtotalPorCategoria, subtotalPorProduto)),
                escolhido.isFreteGratis()));
    }

    /** Promoções automáticas em vigor, para a vitrine anunciar. */
    @Transactional(readOnly = true)
    public List<PromocaoVitrineResponse> promocoesAtivas(Long lojaId) {
        LocalDate hoje = LocalDate.now();
        return repository.findByLojaIdAndAutomaticoTrueOrderById(lojaId).stream()
                .filter(c -> !c.isFreteGratis())
                // O mínimo é uma condição a anunciar, não um motivo para esconder a promoção.
                .filter(c -> c.valePara(c.getValorMinimo() != null && c.getValorMinimo().signum() > 0 ? c.getValorMinimo() : new BigDecimal("0.01"), hoje))
                .map(c -> new PromocaoVitrineResponse(c.getTipo(), c.getValor(), c.getValorMinimo(), c.getValidoAte(), c.getCategoriaLojaId(), c.getProdutoLojaId(), nomeDoEscopo(c)))
                .toList();
    }

    /** Nome do produto ou da categoria a que a promoção se restringe; {@code null} = pedido todo. */
    private String nomeDoEscopo(CupomLoja c) {
        if (c.getProdutoLojaId() != null) {
            return produtoRepository.findById(c.getProdutoLojaId()).map(p -> p.getNome()).orElse(null);
        }
        if (c.getCategoriaLojaId() != null) {
            return categoriaRepository.findById(c.getCategoriaLojaId()).map(x -> x.getNome()).orElse(null);
        }
        return null;
    }

    /** Devolve o uso consumido por um pedido que não vai se concretizar (cancelado/expirado). Nunca fica negativo. */
    @Transactional
    public void devolverUso(Long lojaId, String codigo) {
        repository.buscarParaAtualizar(lojaId, codigo).ifPresent(c -> c.setUsosRealizados(Math.max(0, c.getUsosRealizados() - 1)));
    }

    /**
     * Simulação (sem consumir uso): o comprador tem frete grátis por cupom? Vale o código informado do tipo FRETE_GRATIS
     * ou uma promoção automática FRETE_GRATIS em vigor. Código inexistente/inválido não gera erro — só não concede.
     */
    @Transactional(readOnly = true)
    public boolean concedeFreteGratis(Long lojaId, String codigoInformado, BigDecimal subtotal) {
        LocalDate hoje = LocalDate.now();
        if (codigoInformado != null && !codigoInformado.isBlank()
                && repository.findByLojaIdAndCodigo(lojaId, codigoInformado.trim().toUpperCase(Locale.ROOT))
                        .filter(c -> c.isFreteGratis() && c.valePara(subtotal, hoje)).isPresent()) {
            return true;
        }
        return repository.findByLojaIdAndAutomaticoTrueOrderById(lojaId).stream()
                .anyMatch(c -> c.isFreteGratis() && c.valePara(subtotal, hoje));
    }

    /** {@code freteGratis}: o cupom escolhido zera o frete (e {@code desconto} é zero). */
    public record Resgate(String codigo, BigDecimal desconto, boolean freteGratis) {
    }

    private CupomResponse paraResposta(CupomLoja c) {
        return new CupomResponse(c.getId(), c.getLojaId(), c.getCodigo(), c.getTipo(), c.getValor(), c.getValorMinimo(),
                c.getValidoAte(), c.getUsosMaximos(), c.getUsosRealizados(), c.getSituacao(), c.isAutomatico(), c.getCategoriaLojaId(), c.getProdutoLojaId());
    }
}
