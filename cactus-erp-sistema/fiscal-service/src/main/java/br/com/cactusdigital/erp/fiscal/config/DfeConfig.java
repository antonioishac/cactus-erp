package br.com.cactusdigital.erp.fiscal.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Relógio injetável (testes controlam o intervalo mínimo de consulta) e habilitação do agendador (o job em si é opt-in). */
@Configuration
@EnableScheduling
public class DfeConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock relogio() {
        return Clock.systemUTC();
    }
}
