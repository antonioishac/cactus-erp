package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * @param imagens        ids das imagens, a principal primeiro
 * @param precoAPartirDe menor preço efetivo (promocional quando houver) entre as variantes ativas; null sem variante
 * @param precoDe        preço cheio (riscado) da variante de menor preço quando ela está em promoção; senão null
 * @param descontoPercentual desconto inteiro (%) dessa mesma variante; 0 sem promoção
 * @param novo           cadastrado há até 30 dias
 * @param freteGratis    o menor preço já atinge o limite de frete grátis da loja
 * @param vendidos       unidades em pedidos pagos/enviados/entregues (base do "mais vendidos")
 * @param cores          valores do atributo "Cor" nas variantes ativas
 * @param atributosResumo nome do atributo → valores distintos (máx. 8 por atributo)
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
        long totalAvaliacoes,
        BigDecimal precoDe,
        int descontoPercentual,
        boolean emPromocao,
        boolean novo,
        boolean freteGratis,
        long vendidos,
        Long imagemPrincipalId,
        List<String> cores,
        Map<String, List<String>> atributosResumo) {
}
