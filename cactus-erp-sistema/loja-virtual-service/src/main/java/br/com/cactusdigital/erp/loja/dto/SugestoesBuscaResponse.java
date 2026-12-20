package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/** Autocomplete da busca: produtos, categorias e marcas que casam com o termo (sem acento/maiúscula). */
public record SugestoesBuscaResponse(String termo, List<Produto> produtos, List<Categoria> categorias, List<String> marcas) {

    public record Produto(Long id, String nome, String marca, String categoriaNome, BigDecimal preco, Long imagemId) {
    }

    public record Categoria(Long id, String nome) {
    }
}
