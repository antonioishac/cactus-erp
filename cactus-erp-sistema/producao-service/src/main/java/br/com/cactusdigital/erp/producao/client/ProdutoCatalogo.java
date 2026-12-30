package br.com.cactusdigital.erp.producao.client;


public interface ProdutoCatalogo {

    /** 422 para produto inativo ou excluído do cadastro. */
    default void exigirAtivos(java.util.Collection<Long> produtoIds) {
    }

    /** @throws br.com.cactusdigital.erp.common.exception.BusinessException se o produto não existe. */
    ProdutoInfo buscar(Long produtoId);

    /** Grava o custo do produto fabricado no cadastro, de onde o PDV o sincroniza. */
    void atualizarCusto(Long produtoId, java.math.BigDecimal valorCusto);
}
