package br.com.cactusdigital.erp.financeiro.integration;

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
            "insert ignore into conta_bancaria (id, empresa_id) values (9001, 2)",
            "insert ignore into conta_pagar (id, empresa_id) values (9001, 2)",
            "insert ignore into conta_receber (id, empresa_id) values (9001, 2)",
            "insert ignore into remessa_bancaria (id, empresa_id) values (9001, 2)",
            "insert ignore into baixa_conta_pagar (id, conta_pagar_id) values (9001, 9001)",
            "insert ignore into baixa_conta_receber (id, conta_receber_id) values (9001, 9001)",
            "insert ignore into aplicacao_financeira (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into cheque_emitido (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into cheque_recebido (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into extrato_bancario_importacao (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into extrato_bancario_item (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into movimento_caixa_banco (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into retorno_bancario (id, conta_bancaria_id) values (9001, 9001)",
            "insert ignore into remessa_bancaria_item (id, remessa_id) values (9001, 9001)",
            "insert ignore into retorno_bancario_item (id, retorno_id) values (9001, 9001)",
            "insert ignore into transferencia_bancaria (id, conta_origem_id, conta_destino_id) values (9001, 9001, 9001)");
        tx.executeWithoutResult(s -> {
            jdbc.execute("set foreign_key_checks = 0");
            linhas.forEach(jdbc::execute);
            jdbc.execute("set foreign_key_checks = 1");
        });
        List<String> entidades = List.of("BaixaContaPagar", "BaixaContaReceber", "AplicacaoFinanceira", "ChequeEmitido", "ChequeRecebido", "ExtratoBancarioImportacao", "ExtratoBancarioItem", "MovimentoCaixaBanco", "RetornoBancario", "RemessaBancariaItem", "RetornoBancarioItem", "TransferenciaBancaria");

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
