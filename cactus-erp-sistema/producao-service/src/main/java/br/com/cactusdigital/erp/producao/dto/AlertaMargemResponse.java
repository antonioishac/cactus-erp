package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Fichas cujo preço atual deixa lucro abaixo do alvo do perfil, da pior margem para a melhor.
 * {@code naoAvaliadas} conta as sem preço, com custo incompleto ou com erro no cálculo.
 */
public record AlertaMargemResponse(int avaliadas, int naoAvaliadas, boolean truncado, List<Item> itens) {

    public record Item(Long fichaId, String descricao, Long produtoId, BigDecimal custoUnitario, BigDecimal precoAtual,
            BigDecimal precoSugerido, BigDecimal margemAtualPercentual, BigDecimal lucroAlvoPercentual) {
    }
}
