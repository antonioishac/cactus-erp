package br.com.cactusdigital.erp.agentes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Ponto de entrada do agentes-service (agentes de IA com Spring AI). Mesmo padrão dos demais serviços. */
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
@ConfigurationPropertiesScan
@EnableScheduling
public class AgentesApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentesApplication.class, args);
    }
}
