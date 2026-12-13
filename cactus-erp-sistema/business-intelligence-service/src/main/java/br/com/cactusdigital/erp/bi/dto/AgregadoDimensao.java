package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;

/** Linha agregada do cubo por chave da dimensão num período (resultado de query JPQL). */
public record AgregadoDimensao(String chave, String nome, Long quantidadeVendas, BigDecimal quantidadeItens, BigDecimal valor) {
}
