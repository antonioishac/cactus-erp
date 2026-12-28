package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.loja.dto.FidelidadeDtos;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.service.FidelidadeService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Ganho na entrega, estorno sem duplicar e autoindicação barrada. */
@Testcontainers
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class FidelidadeIntegrationTest {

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
    @Autowired FidelidadeService fidelidade;

    @Test
    void ganhaNaEntregaEstornaUmaVezSoEBarraAutoindicacao() {
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('F', 'fid', NOW(6), NOW(6))");
        long loja = jdbc.queryForObject("SELECT id FROM loja WHERE subdominio = 'fid'", Long.class);
        fidelidade.salvar(loja, new FidelidadeDtos.Programa(true, BigDecimal.ONE, new BigDecimal("0.05"), 10, true, 2,
                BigDecimal.ZERO, new BigDecimal("7"), true, new BigDecimal("10"), true, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO, 5, 100));
        ClienteLoja cliente = cliente(loja, "a@x.com");
        Pedido pedido = pedido(loja, cliente, "100");
        tx.executeWithoutResult(s -> fidelidade.pedidoEntregue(pedido));
        tx.executeWithoutResult(s -> fidelidade.pedidoEntregue(pedido)); // repetido não duplica
        assertThat(saldo(cliente)).isEqualTo("100/1/10.00");
        tx.executeWithoutResult(s -> fidelidade.estornar(pedido, BigDecimal.ONE, "Devolução"));
        tx.executeWithoutResult(s -> fidelidade.estornar(pedido, BigDecimal.ONE, "Devolução"));
        assertThat(saldo(cliente)).isEqualTo("0/0/0.00");

        jdbc.update("UPDATE fidelidade_conta SET codigo_indicacao = 'ABC' WHERE cliente_loja_id = ?", cliente.getId());
        ClienteLoja mesmaPessoa = cliente(loja, "a+1@x.com"); // mesmo telefone
        Pedido outro = pedido(loja, mesmaPessoa, "50");
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> fidelidade.indicar(outro, "abc")))
                .hasMessageContaining("indicação");
    }

    private String saldo(ClienteLoja c) {
        return jdbc.queryForObject("SELECT CONCAT(pontos, '/', selos, '/', credito) FROM fidelidade_conta WHERE cliente_loja_id = ?",
                String.class, c.getId());
    }

    private ClienteLoja cliente(long loja, String email) {
        jdbc.update("INSERT INTO cliente_loja (loja_id, nome, email, telefone, data_criacao, data_atualizacao) "
                + "VALUES (?, 'C', ?, '11999990000', NOW(6), NOW(6))", loja, email);
        ClienteLoja c = new ClienteLoja(loja, "C", email, "11999990000", null);
        c.setId(jdbc.queryForObject("SELECT id FROM cliente_loja WHERE email = ?", Long.class, email));
        return c;
    }

    private Pedido pedido(long loja, ClienteLoja cliente, String total) {
        Pedido p = Pedido.builder().lojaId(loja).clienteLoja(cliente).valorTotal(new BigDecimal(total)).build();
        p.setId(cliente.getId() * 1000);
        return p;
    }
}
