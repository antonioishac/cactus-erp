package br.com.cactusdigital.erp.loja.frete;

import java.math.BigDecimal;

/**
 * Linha do carrinho já com peso e dimensões UNITÁRIOS resolvidos (variante → produto → padrão da loja → padrão global).
 *
 * @param valorTotal valor da linha (preço × quantidade), usado como valor declarado/seguro
 */
public record ItemFrete(BigDecimal pesoKg, BigDecimal comprimentoCm, BigDecimal larguraCm, BigDecimal alturaCm,
        BigDecimal quantidade, BigDecimal valorTotal) {
}
