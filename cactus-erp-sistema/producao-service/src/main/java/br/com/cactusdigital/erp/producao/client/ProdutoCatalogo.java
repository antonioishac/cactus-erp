package br.com.cactusdigital.erp.producao.client;


public interface ProdutoCatalogo {

    /** @throws br.com.cactusdigital.erp.common.exception.BusinessException se o produto não existe. */
    ProdutoInfo buscar(Long produtoId);
}
