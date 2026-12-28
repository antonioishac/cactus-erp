package br.com.cactusdigital.erp.cadastro.dto;

import java.math.BigDecimal;
import java.util.List;

/** Só o que identifica o produto: nada de preço, custo, fiscal ou estoque. */
public record ProdutoIdentificacao(
        Long id, String nome, String codigoInterno, String gtin, String unidade, List<Codigo> codigosBarras) {

    public record Codigo(String codigo, BigDecimal fator) {
    }

    public static ProdutoIdentificacao de(ProdutoResponse p) {
        return new ProdutoIdentificacao(p.id(), p.nome(), p.codigoInterno(), p.gtin(), p.produtoUnidadeSigla(),
                p.codigosBarras().stream().map(c -> new Codigo(c.codigo(), c.fator())).toList());
    }
}
