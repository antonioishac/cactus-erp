package br.com.cactuserp.pdv.config;

import java.util.regex.Pattern;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * TRAVA: contexto de teste NUNCA sobe contra o schema real ({@code cactus_pdv}). Registrada em
 * {@code META-INF/spring.factories} (test resources), roda antes do refresh do contexto, portanto antes do Flyway
 * aplicar qualquer migration. Só passa URL de schema {@code cactus_pdv_e2e}, H2 ou Testcontainers ({@code jdbc:tc:}).
 *
 * <p>Motivo: em 2026-12-23 as migrations V9-V11 foram aplicadas no {@code cactus_pdv} real por um IT sem override
 * de URL (o padrão do application.properties aponta para o real). Agora o padrão de teste é o e2e
 * ({@code src/test/resources/config/application.properties}) e qualquer outra URL derruba o contexto.
 */
public class GuardaSchemaTeste implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Pattern PERMITIDA = Pattern.compile(
            "^jdbc:(h2:.*|tc:.*|mysql://[^/?]+(:\\d+)?/cactus_pdv_e2e(\\?.*)?)$", Pattern.CASE_INSENSITIVE);

    @Override
    public void initialize(ConfigurableApplicationContext contexto) {
        validar(contexto.getEnvironment().getProperty("spring.datasource.url"));
    }

    /** @throws IllegalStateException se a URL não for de schema de teste. */
    public static void validar(String url) {
        if (url == null || !PERMITIDA.matcher(url.trim()).matches()) {
            throw new IllegalStateException("TRAVA DE TESTE: spring.datasource.url=" + url + " nao e um schema de teste. "
                    + "Testes so podem usar jdbc:mysql://.../cactus_pdv_e2e (ou H2/Testcontainers); o schema real "
                    + "cactus_pdv nunca. Remova SPRING_DATASOURCE_URL do ambiente / o override da URL no teste.");
        }
    }
}
