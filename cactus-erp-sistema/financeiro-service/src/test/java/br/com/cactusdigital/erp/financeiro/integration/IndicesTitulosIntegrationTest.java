package br.com.cactusdigital.erp.financeiro.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Migrations do zero e os índices das listagens de títulos disponíveis para o MySQL. */
@Testcontainers
@SpringBootTest
class IndicesTitulosIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void listagensDeTitulosUsamIndiceDeVencimento() {
        for (String tabela : new String[] {"conta_receber", "conta_pagar"}) {
            var pagina = jdbc.queryForList("EXPLAIN SELECT * FROM " + tabela
                    + " WHERE empresa_id = 1 ORDER BY data_vencimento LIMIT 20").get(0);
            var emAberto = jdbc.queryForList("EXPLAIN SELECT * FROM " + tabela + " WHERE empresa_id = 1 "
                    + "AND situacao IN ('ABERTA','PARCIAL') AND data_vencimento BETWEEN '2026-01-01' AND '2026-12-31'").get(0);
            System.out.println("EXPLAIN " + tabela + ": " + pagina + " | " + emAberto);
            assertThat(String.valueOf(pagina.get("possible_keys"))).contains("_empresa_venc");
            assertThat(String.valueOf(emAberto.get("possible_keys"))).contains("_empresa_sit_venc");
        }
    }
}
