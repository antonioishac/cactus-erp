package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * @param imagens        ids das imagens, a principal primeiro
 * @param precoAPartirDe menor preço efetivo (promocional quando houver) entre as variantes ativas; null sem variante
 */
public record ProdutoVitrineResponse(
        Long id,
        Long categoriaId,
        String categoriaNome,
        String nome,
        String descricao,
        String marca,
        BigDecimal precoAPartirDe,
        boolean disponivel,
        List<VarianteVitrineResponse> variantes,
        List<Long> imagens,
        /** Média das avaliações publicadas; nulo sem avaliação. */
        Double notaMedia,
        long totalAvaliacoes) {
}
