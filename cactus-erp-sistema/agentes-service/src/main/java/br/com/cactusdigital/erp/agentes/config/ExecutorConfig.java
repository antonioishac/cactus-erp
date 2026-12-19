package br.com.cactusdigital.erp.agentes.config;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ExecutorConfig {

    /** As execuções manuais rodam em threads virtuais: ficam esperando o modelo sem ocupar thread de plataforma. */
    @Bean("agentesExecutor")
    public Executor agentesExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
