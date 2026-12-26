package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Registro filho de outra empresa não é visível ao usuário; token de serviço continua livre. */
@Testcontainers
@SpringBootTest
class IsolamentoRegistroFilhoTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired EntityManager em;

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void filhoDeOutraEmpresaNegado() {
        List<String> linhas = List.of(
            "insert ignore into nota_fiscal_eletronica (id, empresa_id) values (9001, 2)",
            "insert ignore into nota_fiscal_consumidor (id, empresa_id) values (9001, 2)",
            "insert ignore into nota_fiscal_servico (id, empresa_id) values (9001, 2)",
            "insert ignore into cte_cabecalho (id, empresa_id) values (9001, 2)",
            "insert ignore into mdfe_cabecalho (id, empresa_id) values (9001, 2)",
            "insert ignore into saga_execucao (id, empresa_id) values (9001, 2)",
            "insert ignore into carta_correcao_nfe (id, nota_fiscal_id) values (9001, 9001)",
            "insert ignore into nota_fiscal_eletronica_xml (nota_fiscal_id) values (9001)",
            "insert ignore into nota_fiscal_eletronica_item (id, nota_fiscal_id) values (9001, 9001)",
            "insert ignore into nota_fiscal_consumidor_item (id, nota_fiscal_consumidor_id) values (9001, 9001)",
            "insert ignore into nota_fiscal_servico_item (id, nota_fiscal_servico_id) values (9001, 9001)",
            "insert ignore into cte_componente (id, cte_cabecalho_id) values (9001, 9001)",
            "insert ignore into cte_documento_transportado (id, cte_cabecalho_id) values (9001, 9001)",
            "insert ignore into cte_duplicata (id, cte_cabecalho_id) values (9001, 9001)",
            "insert ignore into mdfe_documento_vinculado (id, mdfe_cabecalho_id) values (9001, 9001)");
        tx.executeWithoutResult(s -> {
            jdbc.execute("set foreign_key_checks = 0");
            linhas.forEach(jdbc::execute);
            jdbc.execute("set foreign_key_checks = 1");
        });
        List<String> entidades = List.of("CartaCorrecaoNfe", "NotaFiscalEletronicaXml", "NotaFiscalEletronicaItem", "NotaFiscalConsumidorItem", "NotaFiscalServicoItem", "CteComponente", "CteDocumentoTransportado", "CteDuplicata", "MdfeDocumentoVinculado", "SagaExecucao");

        entidades.forEach(e -> assertThat(contar(e)).as("serviço: " + e).isEqualTo(1));
        usuarioDaEmpresa(2L);
        entidades.forEach(e -> assertThat(contar(e)).as("própria empresa: " + e).isEqualTo(1));
        usuarioDaEmpresa(1L);
        entidades.forEach(e -> assertThat(contar(e)).as("outra empresa: " + e).isZero());
    }

    private long contar(String entidade) {
        return tx.execute(s -> em.createQuery(
                "select count(x) from " + entidade + " x where x.id = 9001L", Long.class).getSingleResult());
    }

    private static void usuarioDaEmpresa(Long empresaId) {
        Jwt token = Jwt.withTokenValue("t").header("alg", "none")
                .claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", empresaId))).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
