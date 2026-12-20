package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.AtualizacaoLoteRequest;
import br.com.cactusdigital.erp.loja.dto.AtualizacaoLoteResponse;
import br.com.cactusdigital.erp.loja.entity.CategoriaLoja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Edição em lote do catálogo (situação, categoria e reajuste percentual de preço), tudo ou nada. */
@Service
@RequiredArgsConstructor
public class ProdutoLojaLoteService {

    private static final BigDecimal MINIMO = BigDecimal.valueOf(-90);
    private static final BigDecimal MAXIMO = BigDecimal.valueOf(500);

    private final ProdutoLojaRepository repository;
    private final CategoriaLojaRepository categoriaRepository;
    private final EscopoLoja escopo;

    @Transactional
    public AtualizacaoLoteResponse aplicar(AtualizacaoLoteRequest r) {
        if (r.situacao() == null && r.categoriaLojaId() == null && r.ajustePercentualPreco() == null) {
            throw new BusinessException(LojaVirtualErrorCode.LOTE_SEM_ALTERACAO);
        }
        BigDecimal ajuste = r.ajustePercentualPreco();
        if (ajuste != null && (ajuste.compareTo(MINIMO) < 0 || ajuste.compareTo(MAXIMO) > 0)) {
            throw new BusinessException(LojaVirtualErrorCode.LOTE_AJUSTE_PRECO_INVALIDO);
        }
        Set<Long> ids = Set.copyOf(r.produtoIds());
        List<ProdutoLoja> produtos = repository.buscarComVariantes(List.copyOf(ids));
        if (produtos.size() != ids.size()) {
            throw new BusinessException(LojaVirtualErrorCode.LOTE_PRODUTO_INVALIDO);
        }
        Set<Long> lojas = produtos.stream().map(ProdutoLoja::getLojaId).collect(Collectors.toSet());
        lojas.forEach(escopo::exigir);
        CategoriaLoja categoria = null;
        if (r.categoriaLojaId() != null) {
            if (lojas.size() != 1) {
                throw new BusinessException(LojaVirtualErrorCode.LOTE_PRODUTO_INVALIDO);
            }
            Long loja = lojas.iterator().next();
            categoria = categoriaRepository.findById(r.categoriaLojaId()).filter(c -> c.getLojaId().equals(loja))
                    .orElseThrow(() -> NotFoundException.of("Categoria", r.categoriaLojaId()));
        }
        BigDecimal fator = ajuste == null ? null
                : BigDecimal.ONE.add(ajuste.divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP));
        int variantesAjustadas = 0;
        for (ProdutoLoja produto : produtos) {
            if (r.situacao() != null) {
                produto.setSituacao(r.situacao());
            }
            if (categoria != null) {
                produto.setCategoriaLoja(categoria);
            }
            if (fator != null) {
                for (VarianteProdutoLoja v : produto.getVariantes()) {
                    v.setPrecoVenda(v.getPrecoVenda().multiply(fator).setScale(2, RoundingMode.HALF_UP));
                    if (v.getPrecoPromocional() != null) {
                        v.setPrecoPromocional(v.getPrecoPromocional().multiply(fator).setScale(2, RoundingMode.HALF_UP));
                    }
                    variantesAjustadas++;
                }
            }
        }
        return new AtualizacaoLoteResponse(produtos.size(), variantesAjustadas);
    }
}
