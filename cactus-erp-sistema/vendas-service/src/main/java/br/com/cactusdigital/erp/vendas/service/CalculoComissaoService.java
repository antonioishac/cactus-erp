package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.entity.ComissaoObjetivo;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.repository.ComissaoObjetivoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Comissão de um item: objetivo do produto no perfil do vendedor; sem objetivo, o percentual do vendedor. */
@Service
@RequiredArgsConstructor
public class CalculoComissaoService {

    private final ComissaoObjetivoRepository objetivoRepository;

    public BigDecimal doItem(Vendedor vendedor, Long produtoId, BigDecimal quantidade, BigDecimal valorItem) {
        Long perfilId = vendedor.getComissaoPerfil() != null ? vendedor.getComissaoPerfil().getId() : null;
        ComissaoObjetivo objetivo = perfilId != null
                ? objetivoRepository.findByComissaoPerfilIdAndProdutoId(perfilId, produtoId).orElse(null)
                : null;
        if (objetivo != null && objetivo.getTaxaPagamento() != null) {
            return percentual(valorItem, objetivo.getTaxaPagamento());
        }
        if (objetivo != null && objetivo.getValorPagamento() != null) {
            return objetivo.getValorPagamento().multiply(quantidade);
        }
        return vendedor.getComissaoPercentual() != null
                ? percentual(valorItem, vendedor.getComissaoPercentual())
                : BigDecimal.ZERO;
    }

    private static BigDecimal percentual(BigDecimal valor, BigDecimal taxa) {
        return valor.multiply(taxa).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
    }
}
