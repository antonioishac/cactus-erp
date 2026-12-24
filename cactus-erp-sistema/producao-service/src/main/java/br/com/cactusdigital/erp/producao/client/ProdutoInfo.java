package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;

/** O que o PCP precisa saber do produto (cadastro-base). */
public record ProdutoInfo(Long id, String codigoInterno, String nome, String produtoUnidadeSigla,
        BigDecimal valorCusto, BigDecimal valorCompra, BigDecimal valorVenda) {
}
