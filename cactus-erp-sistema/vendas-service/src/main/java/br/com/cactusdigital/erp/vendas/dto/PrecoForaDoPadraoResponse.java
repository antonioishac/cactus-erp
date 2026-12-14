package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;

/** Item vendido no PDV bem abaixo do preço médio praticado do mesmo produto. */
public record PrecoForaDoPadraoResponse(Long itemId, Long vendaId, Long produtoId, String produtoNome, Long pdvOperadorId,
        BigDecimal precoPraticado, BigDecimal precoMedio) {
}
