package br.com.cactusdigital.erp.agentes.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Parâmetros de {@code cactus.agentes.*}. */
@ConfigurationProperties(prefix = "cactus.agentes")
public record AgentesProperties(Modelos modelos, Agendamento agendamento, Imagens imagens) {

    public record Modelos(String localVisao, Nuvem nuvem) {
    }

    public record Nuvem(String apiKey, String modelo) {
        public boolean disponivel() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record Agendamento(String cron) {
    }

    public record Imagens(int lote, int tamanhoSaida, String openFoodFactsUrl, String cosmosToken, String cosmosUrl, String userAgent) {
        public boolean cosmosAtivo() {
            return cosmosToken != null && !cosmosToken.isBlank();
        }
    }
}
