package br.com.cactusdigital.erp.mobile;

import br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Ponto de entrada do mobile-bff-service (histórico de alertas do celular). Mesmo padrão dos demais serviços. */
@IsolamentoPorEmpresa
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
@EnableScheduling
public class CactusMobileApplication {

    public static void main(String[] args) {
        SpringApplication.run(CactusMobileApplication.class, args);
    }
}
