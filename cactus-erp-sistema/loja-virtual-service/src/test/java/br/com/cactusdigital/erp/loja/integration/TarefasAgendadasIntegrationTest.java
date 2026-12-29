package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import br.com.cactusdigital.erp.loja.service.NotificacaoPedidoService;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** O envio agendado grava o que enviou e não roda enquanto outra réplica o está executando. */
@Testcontainers
// Sem o atraso inicial, a execução agendada da subida disputa a trava e a pendência com o teste.
@SpringBootTest(properties = {"cactus.loja.notificacao.dispatch-delay-ms=3600000",
        "cactus.loja.notificacao.dispatch-initial-delay-ms=3600000"})
class TarefasAgendadasIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired NotificacaoPedidoService servico;
    @Autowired NotificacaoLojaRepository repository;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @Test
    void envioAgendadoMarcaComoEnviada() {
        long id = pendente();

        servico.despacharAgendado();

        assertThat(situacao(id)).isEqualTo("ENVIADA");
    }

    @Test
    void comATravaDeOutraReplicaNadaEhEnviado() throws Exception {
        long id = pendente();
        try (Connection outraReplica = dataSource.getConnection(); Statement comando = outraReplica.createStatement()) {
            comando.execute("SELECT GET_LOCK(CONCAT(DATABASE(), ':notificacao-envio'), 5)");

            servico.despacharAgendado();
            assertThat(situacao(id)).isEqualTo("PENDENTE");

            comando.execute("SELECT RELEASE_LOCK(CONCAT(DATABASE(), ':notificacao-envio'))");
        }
        servico.despacharAgendado();
        assertThat(situacao(id)).isEqualTo("ENVIADA");
    }

    private long pendente() {
        return repository.save(NotificacaoLoja.builder()
                .evento(EventoNotificacao.ACESSO_CONTA)
                .destinatario("comprador@exemplo.com")
                .assunto("Teste")
                .corpo("Teste")
                .build()).getId();
    }

    private String situacao(long id) {
        return jdbc.queryForObject("SELECT situacao FROM notificacao_loja WHERE id = ?", String.class, id);
    }
}
