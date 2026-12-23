package br.com.cactusdigital.erp.fiscal.sefaz;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Distribuição DF-e ({@code cactus.fiscal.dfe.*}).
 *
 * @param intervaloMinimoConsulta espera mínima entre consultas quando a SEFAZ não tem documento novo (137) ou reclama
 *        de consumo indevido (656). Nunca menos de 1 hora, mesmo que a configuração peça menos.
 * @param esperaAposFalha espera após falha de comunicação (sem resposta utilizável), para não insistir em cima de uma
 *        SEFAZ instável.
 * @param maxLotesPorConsulta quantos lotes (até 50 documentos cada) uma única execução pode consumir seguidamente.
 * @param agendamento job agendado; DESLIGADO por padrão, e ainda exige cada empresa marcada para o agendamento.
 */
@ConfigurationProperties("cactus.fiscal.dfe")
public record DfeProperties(Duration intervaloMinimoConsulta, Duration esperaAposFalha, Integer maxLotesPorConsulta, Agendamento agendamento) {

    public static final Duration PISO_INTERVALO = Duration.ofHours(1);

    public DfeProperties {
        intervaloMinimoConsulta = intervaloMinimoConsulta == null || intervaloMinimoConsulta.compareTo(PISO_INTERVALO) < 0
                ? PISO_INTERVALO : intervaloMinimoConsulta;
        esperaAposFalha = esperaAposFalha == null ? Duration.ofMinutes(10) : esperaAposFalha;
        maxLotesPorConsulta = maxLotesPorConsulta == null || maxLotesPorConsulta < 1 ? 5 : maxLotesPorConsulta;
        agendamento = agendamento == null ? new Agendamento(false, null) : agendamento;
    }

    public record Agendamento(boolean habilitado, String cron) {
    }
}
