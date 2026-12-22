package br.com.cactusdigital.erp.agentes.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Parâmetros de {@code cactus.agentes.qualidade.*}: tamanho da varredura e teto de custo do modelo por rodada. */
@ConfigurationProperties(prefix = "cactus.agentes.qualidade")
public record QualidadeCadastroProperties(
        @DefaultValue("5000") int maxProdutos,
        @DefaultValue("300") int maxSugestoes,
        @DefaultValue("10") int maxRelacionados,
        @DefaultValue("60") int maxOpcoesModelo,
        @DefaultValue("20") int maxChamadasModelo,
        @DefaultValue("6000") long maxTokensRodada) {
}
