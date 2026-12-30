package br.com.cactusdigital.erp.vendas.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.vendas.service.RelatorioVendasService;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Relatórios por período só somam vendas e comissões da empresa do usuário. */
@Testcontainers
@SpringBootTest
class RelatorioVendasIsolamentoTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> MYSQL.getJdbcUrl() + "?zeroDateTimeBehavior=CONVERT_TO_NULL"); // inserts mínimos deixam datas zeradas
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired RelatorioVendasService service;

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void relatoriosNaoMostramOutraEmpresa() {
        List<String> linhas = List.of(
            "insert ignore into venda_cabecalho (id, empresa_id, vendedor_id, cliente_id, situacao, data_venda, valor_total, tipo_frete) "
                    + "values (9101, 2, 9101, 1, 'CONFIRMADA', '2026-05-10', 100, 'CIF')",
            "insert ignore into venda_item (id, venda_id, produto_id, quantidade, valor_total) values (9101, 9101, 1, 1, 100)",
            "insert ignore into venda_comissao (id, venda_id, vendedor_id, valor_comissao, data_lancamento) "
                    + "values (9101, 9101, 9101, 5, '2026-05-10')",
            "insert ignore into venda_pdv (id, empresa_id, vendedor_id, situacao, data_hora_venda, valor_final, valor_comissao, origem_venda) "
                    + "values (9101, 2, 9102, 'FECHADA', '2026-05-10 15:00:00', 50, 2, 'BALCAO')",
            "insert ignore into venda_pdv_item (id, venda_pdv_id, produto_id, quantidade, quantidade_devolvida, valor_total) "
                    + "values (9101, 9101, 2, 1, 0, 50)");
        tx.executeWithoutResult(s -> {
            jdbc.execute("set foreign_key_checks = 0");
            linhas.forEach(jdbc::execute);
            jdbc.execute("set foreign_key_checks = 1");
        });
        LocalDate inicio = LocalDate.of(2026, 5, 1);
        LocalDate fim = LocalDate.of(2026, 5, 31);

        usuarioDaEmpresa(2L);
        assertThat(service.vendasPorPeriodo(inicio, fim, null, null, null)).hasSize(2);
        assertThat(service.produtosMaisVendidos(inicio, fim, null)).hasSize(2);
        assertThat(service.comissoesPorVendedor(inicio, fim)).hasSize(2);

        usuarioDaEmpresa(1L);
        assertThat(service.vendasPorPeriodo(inicio, fim, null, null, null)).isEmpty();
        assertThat(service.produtosMaisVendidos(inicio, fim, null)).isEmpty();
        assertThat(service.comissoesPorVendedor(inicio, fim)).isEmpty();
    }

    private static void usuarioDaEmpresa(Long empresaId) {
        Jwt token = Jwt.withTokenValue("t").header("alg", "none")
                .claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", empresaId))).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
