package br.com.cactusdigital.erp.producao;

import br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

/** Ponto de entrada do producao-service (porta 8097). O {@link EntityScan} inclui os converters do {@code common}. */
@IsolamentoPorEmpresa
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
public class CactusProducaoApplication {

    public static void main(String[] args) {
        SpringApplication.run(CactusProducaoApplication.class, args);
    }
}
