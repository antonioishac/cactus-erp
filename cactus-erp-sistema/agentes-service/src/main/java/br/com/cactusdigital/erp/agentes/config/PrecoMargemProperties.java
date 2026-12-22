package br.com.cactusdigital.erp.agentes.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Parâmetros de {@code cactus.agentes.preco.*}. Margens são fração do PREÇO de venda (0.20 = 20%). Piso e teto limitam
 * qualquer sugestão: nunca abaixo da margem-piso-promocao, nunca um aumento maior que reajuste-maximo de uma vez.
 */
@ConfigurationProperties(prefix = "cactus.agentes.preco")
public record PrecoMargemProperties(
        @DefaultValue("0.15") BigDecimal margemMinima,
        @DefaultValue("0.25") BigDecimal margemAlvo,
        @DefaultValue("0.05") BigDecimal margemPisoPromocao,
        @DefaultValue("0.30") BigDecimal reajusteMaximo,
        @DefaultValue("0.10") BigDecimal descontoPromocao,
        @DefaultValue("0.01") BigDecimal toleranciaCusto,
        @DefaultValue("FINAL_90") Arredondamento arredondamento,
        @DefaultValue("60") int diasEstoqueParado,
        @DefaultValue("2000") int maxProdutos,
        @DefaultValue("200") int maxSugestoes,
        @DefaultValue("10") int maxChamadasModelo,
        @DefaultValue("4000") long maxTokensRodada) {

    /** Arredondamento psicológico do preço sugerido. */
    public enum Arredondamento { NENHUM, FINAL_90, FINAL_99 }
}
