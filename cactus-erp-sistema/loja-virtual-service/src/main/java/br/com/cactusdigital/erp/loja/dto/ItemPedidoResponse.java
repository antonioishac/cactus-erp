package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;

public record ItemPedidoResponse(
        Long id,
        Long varianteProdutoLojaId,
        String skuSnapshot,
        String nomeSnapshot,
        String ncmSnapshot,
        String csosnSnapshot,
        Long produtoErpIdSnapshot,
        BigDecimal quantidade,
        BigDecimal precoUnitario,
        BigDecimal valorTotal,
        java.util.List<br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida> opcoes,
        String observacao) {
}
