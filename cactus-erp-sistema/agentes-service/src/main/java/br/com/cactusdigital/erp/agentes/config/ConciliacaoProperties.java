package br.com.cactusdigital.erp.agentes.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Parâmetros de {@code cactus.agentes.conciliacao.*}: regras do casamento e teto de custo do modelo. */
@ConfigurationProperties(prefix = "cactus.agentes.conciliacao")
public record ConciliacaoProperties(
        @DefaultValue("0.60") BigDecimal pontuacaoMinima,
        @DefaultValue("0.05") BigDecimal margemEmpate,
        @DefaultValue("5") int toleranciaDias,
        @DefaultValue("20") int maxChamadasModelo,
        @DefaultValue("8000") long maxTokensRodada) {
}
