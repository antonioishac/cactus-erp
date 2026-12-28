package br.com.cactusdigital.erp.ged;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

/**
 * Ponto de entrada do gestao-documentos-service. Mesmo padrão de
 * {@code scanBasePackages}/{@link EntityScan} dos demais serviços — ver Javadoc de
 * {@code CactusCadastroBaseApplication} pro porquê do {@link EntityScan} explícito ser
 * necessário (sem ele, {@code @Converter(autoApply=true)} do {@code common} não é
 * descoberto pelo Hibernate).
 */
@br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
public class CactusGedApplication {

    public static void main(String[] args) {
        SpringApplication.run(CactusGedApplication.class, args);
    }
}
