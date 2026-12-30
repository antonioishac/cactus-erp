package br.com.cactusdigital.erp.vendas.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.vendas.service.RelatorioVendasService;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Relatórios por período: nº de SQL não cresce com o volume e o filtro de data usa índice. */
@Testcontainers
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class RelatorioDesempenhoIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired RelatorioVendasService relatorios;
    @Autowired EntityManagerFactory emf;
    @Autowired JdbcTemplate jdbc;

    @Test
    void comissoesNaoFazUmaConsultaPorVendaEPeriodoUsaIndice() {
        for (int i = 1; i <= 200; i++) {
            // uma venda por dia: o período consultado é uma fração pequena da tabela
            String data = LocalDate.of(2025, 1, 1).plusDays(i).toString();
            jdbc.update("INSERT INTO venda_pdv (id, empresa_id, registro_sincronizacao_id, id_origem, pdv_caixa_id,"
                    + " data_hora_venda, origem_venda, situacao, valor_total_produtos, valor_final, valor_recebido,"
                    + " vendedor_id, valor_comissao, data_criacao, data_atualizacao)"
                    + " VALUES (?,1,?,?,1,?,'BALCAO','FECHADA',10,10,10,7,1,NOW(),NOW())", i, i, "v" + i, data + " 12:00:00");
            jdbc.update("INSERT INTO venda_pdv_item (venda_pdv_id, numero_item, produto_id, quantidade, valor_unitario,"
                    + " valor_total, data_criacao, data_atualizacao) VALUES (?,1,1,1,10,10,NOW(),NOW())", i);
        }
        var estatisticas = emf.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();

        var linhas = relatorios.comissoesPorVendedor(LocalDate.of(2025, 1, 2), LocalDate.of(2025, 1, 11));

        assertThat(linhas).singleElement().satisfies(l -> assertThat(l.valorComissaoTotal()).isEqualByComparingTo("10"));
        assertThat(estatisticas.getPrepareStatementCount()).isLessThanOrEqualTo(3);

        jdbc.execute("ANALYZE TABLE venda_pdv");
        assertThat(indiceUsado("SELECT * FROM venda_pdv WHERE situacao = 'FECHADA'"
                + " AND data_hora_venda >= '2025-01-02' AND data_hora_venda < '2025-01-12'"))
                .isEqualTo("idx_venda_pdv_situacao_data");
    }

    private String indiceUsado(String sql) {
        return (String) jdbc.queryForList("EXPLAIN " + sql).get(0).get("key");
    }
}
