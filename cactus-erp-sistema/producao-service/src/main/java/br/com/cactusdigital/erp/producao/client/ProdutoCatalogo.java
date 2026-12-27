package br.com.cactusdigital.erp.producao.client;


public interface ProdutoCatalogo {

    /** @throws br.com.cactusdigital.erp.common.exception.BusinessException se o produto não existe. */
    ProdutoInfo buscar(Long produtoId);

    /** Grava o custo do produto fabricado no cadastro, de onde o PDV o sincroniza. */
    void atualizarCusto(Long produtoId, java.math.BigDecimal valorCusto);
}
