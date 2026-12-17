package br.com.cactuserp.pdv.config;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * O contexto inteiro do PDV sobe (Hibernate, Flyway, serviços) no schema de teste {@code cactus_pdv_e2e}, que o Flyway
 * cria sozinho a partir das migrations. Nunca aponta para o schema real. Fora do {@code mvn test} padrão (sufixo IT).
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}"})
class ContextoFlywayIT {

    @Autowired JdbcTemplate jdbc;

    @Test
    void migrationsAplicadasEMapeamentoDasEntidadesBateComOSchema() {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("cactus_pdv_e2e");
        Integer ok = jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version IN ('1','2','3')", Integer.class);
        assertThat(ok).isEqualTo(3);
    }
}
