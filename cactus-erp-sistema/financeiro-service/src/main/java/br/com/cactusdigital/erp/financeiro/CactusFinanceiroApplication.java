package br.com.cactusdigital.erp.financeiro;

import br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Ponto de entrada do financeiro-service. Mesmo padrão de {@code scanBasePackages}/
 * {@link EntityScan} dos demais serviços — ver Javadoc de
 * {@code CactusCadastroBaseApplication} pro porquê do {@link EntityScan} explícito ser
 * necessário (sem ele, {@code @Converter(autoApply=true)} do {@code common} não é
 * descoberto pelo Hibernate).
 */
@IsolamentoPorEmpresa
@EnableScheduling
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
public class CactusFinanceiroApplication {

    public static void main(String[] args) {
        SpringApplication.run(CactusFinanceiroApplication.class, args);
    }
}
