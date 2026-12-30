package br.com.cactusdigital.erp.bi.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.bi.service.IndicadoresService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Valor de estoque, curva ABC e compras por fornecedor só mostram a empresa do usuário. */
@Testcontainers
@SpringBootTest
class IsolamentoSnapshotsIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> MYSQL.getJdbcUrl() + "?zeroDateTimeBehavior=CONVERT_TO_NULL"); // inserts mínimos deixam datas zeradas
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired javax.sql.DataSource dataSource;
    @Autowired IndicadoresService service;

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void snapshotsDeOutraEmpresaNaoAparecem() {
        List.of(
            "insert ignore into deposito_dim (id, deposito_id, nome, empresa_id) values (1, 9101, 'Filial', 2)",
            "insert ignore into estoque_valor_snapshot (id, data_referencia, deposito_id, produto_id) values (1, '2026-05-10', 9101, 1)",
            "insert ignore into curva_abc_snapshot (id, data_referencia, deposito_id, produto_id, classificacao) "
                    + "values (1, '2026-05-10', 9101, 1, 'A')",
            "insert ignore into compras_fornecedor_resumo (id, ano_mes, empresa_id, fornecedor_id) values (1, '2026-05', 2, 1)")
                .forEach(new JdbcTemplate(dataSource)::execute);
        LocalDate data = LocalDate.of(2026, 5, 10);

        usuarioDaEmpresa(1L);
        assertThat(service.estoqueValor(data, null)).isEmpty();
        assertThat(service.estoqueValor(data, 9101L)).isEmpty();
        assertThat(service.curvaAbc(data, null)).isEmpty();
        assertThat(service.comprasFornecedor("2026-05")).isEmpty();

        usuarioDaEmpresa(2L);
        assertThat(service.curvaAbc(data, null)).hasSize(1);
        assertThat(service.comprasFornecedor("2026-05")).hasSize(1);
    }

    private static void usuarioDaEmpresa(Long empresaId) {
        Jwt token = Jwt.withTokenValue("t").header("alg", "none")
                .claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", empresaId))).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
