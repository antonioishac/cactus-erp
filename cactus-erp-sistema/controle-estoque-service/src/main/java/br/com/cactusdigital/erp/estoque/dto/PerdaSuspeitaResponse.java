package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/**
 * {@code dimensao}: PRODUTO, TURNO ou DEPOSITO. {@code chave} é o rótulo (nome do produto/depósito ou turno).
 * {@code quantidade} (falta líquida das sobras) só existe por produto: unidades diferentes não se somam.
 */
public record PerdaSuspeitaResponse(String dimensao, Long produtoId, String chave, int ocorrencias, int produtos,
        BigDecimal quantidade, BigDecimal valor) {

    public PerdaSuspeitaResponse comNome(String nome) {
        return new PerdaSuspeitaResponse(dimensao, produtoId, nome, ocorrencias, produtos, quantidade, valor);
    }

    public PerdaSuspeitaResponse semValor() {
        return new PerdaSuspeitaResponse(dimensao, produtoId, chave, ocorrencias, produtos, quantidade, null);
    }
}
