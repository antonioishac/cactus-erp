package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste de integração opt-in: monta o payload da venda 1 do schema de teste (PDV_E2E_SCHEMA) com o JDBC real
 * e grava o JSON em PDV_E2E_SAIDA. Só roda com PDV_E2E_SCHEMA, DB_PASSWORD e PDV_E2E_SAIDA definidos.
 */
@EnabledIfEnvironmentVariable(named = "PDV_E2E_SCHEMA", matches = ".+")
class MontadorPayloadErpBancoRealTest {

    @Test
    void montaPayloadDaVendaComTefContraMySqlReal() throws Exception {
        br.com.cactuserp.pdv.config.GuardaSchemaTeste.validar("jdbc:mysql://localhost:3306/" + System.getenv("PDV_E2E_SCHEMA"));
        var ds = new DriverManagerDataSource("jdbc:mysql://localhost:3306/" + System.getenv("PDV_E2E_SCHEMA"),
                "root", System.getenv("DB_PASSWORD"));
        Map<String, Object> payload = new MontadorPayloadErp(new JdbcTemplate(ds), null).venda(1L);

        assertThat((java.util.List<?>) payload.get("pagamentos")).hasSize(3);
        Files.writeString(Path.of(System.getenv("PDV_E2E_SAIDA")), new ObjectMapper().writeValueAsString(payload));
    }
}
