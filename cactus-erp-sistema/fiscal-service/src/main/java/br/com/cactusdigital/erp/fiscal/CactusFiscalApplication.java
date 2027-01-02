package br.com.cactusdigital.erp.fiscal;

import br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa;
import org.springframework.boot.SpringApplication;
import br.com.cactusdigital.erp.fiscal.sefaz.FiscalProperties;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

/**
 * Ponto de entrada do fiscal-service. Mesmo padrão de {@code scanBasePackages}/
 * {@link EntityScan} dos demais serviços — ver Javadoc de
 * {@code CactusCadastroBaseApplication} pro porquê do {@link EntityScan} explícito ser
 * necessário (sem ele, {@code @Converter(autoApply=true)} do {@code common} não é
 * descoberto pelo Hibernate).
 */
@IsolamentoPorEmpresa
@SpringBootApplication(scanBasePackages = "br.com.cactusdigital.erp")
@EntityScan(basePackages = "br.com.cactusdigital.erp")
@EnableConfigurationProperties({FiscalProperties.class, br.com.cactusdigital.erp.fiscal.sefaz.CteSimplesNacionalProperties.class,
        br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties.class,
        br.com.cactusdigital.erp.fiscal.sefaz.IbsCbsProperties.class,
        br.com.cactusdigital.erp.fiscal.sefaz.DfeProperties.class})
public class CactusFiscalApplication {

    public static void main(String[] args) {
        SpringApplication.run(CactusFiscalApplication.class, args);
    }
}
