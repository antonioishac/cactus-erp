package br.com.cactusdigital.erp.agentes.cliente;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/** Custo, última compra e preço do produto (o resto da resposta do cadastro é ignorado). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProdutoPreco(Long id, String nome, BigDecimal valorCusto, BigDecimal valorCompra, BigDecimal valorVenda) {
}
