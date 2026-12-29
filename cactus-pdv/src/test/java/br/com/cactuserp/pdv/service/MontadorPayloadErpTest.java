package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * Executa de verdade, no schema {@code cactus_pdv_e2e}, as consultas que montam a venda para o ERP: erro de SQL aqui deixava
 * a venda presa no PDV. Roda no {@code mvn test} quando há {@code DB_PASSWORD}; tudo é desfeito ao fim.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class MontadorPayloadErpTest {

    private static final long ID = 987_000_001L;

    private SingleConnectionDataSource conexao;
    private JdbcTemplate jdbc;

    @BeforeEach
    void semear() throws SQLException {
        conexao = new SingleConnectionDataSource("jdbc:mysql://localhost:3306/cactus_pdv_e2e", "root",
                System.getenv("DB_PASSWORD"), true);
        conexao.getConnection().setAutoCommit(false);
        jdbc = new JdbcTemplate(conexao);
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        jdbc.update("INSERT INTO PDV_CAIXA (ID, NOME) VALUES (?, 'CAIXA TESTE MONTADOR')", ID);
        jdbc.update("INSERT INTO PDV_OPERADOR (ID, ID_COLABORADOR, LOGIN, SENHA) VALUES (?, ?, 'montador.teste', 'x')", ID, ID);
        jdbc.update("INSERT INTO PDV_MOVIMENTO (ID, ID_PDV_OPERADOR, ID_PDV_CAIXA, STATUS_MOVIMENTO) VALUES (?, ?, ?, 'A')", ID, ID, ID);
        jdbc.update("INSERT INTO PRODUTO (ID, ID_ERP, NOME, ID_PRODUTO_UNIDADE, ID_TRIBUT_GRUPO_TRIBUTARIO, "
                + "ID_PRODUTO_TIPO, ID_PRODUTO_SUBGRUPO) VALUES (?, ?, 'PRODUTO MONTADOR', 1, 1, 1, 1)", ID, ID);
        jdbc.update("INSERT INTO PDV_VENDA_CABECALHO (ID, ID_PDV_MOVIMENTO, DATA_VENDA, HORA_VENDA, VALOR_TOTAL_PRODUTOS, "
                + "VALOR_FINAL, STATUS_VENDA, ID_VENDEDOR_ERP) VALUES (?, ?, '2026-01-02', '10:11:12', 25, 25, 'F', 7)", ID, ID);
        jdbc.update("INSERT INTO PDV_VENDA_DETALHE (ID_PRODUTO, ID_PDV_VENDA_CABECALHO, ITEM, QUANTIDADE, VALOR_UNITARIO, "
                + "VALOR_OPCOES, TEXTO_OPCOES, VALOR_TOTAL, VALOR_TOTAL_ITEM, ID_VENDEDOR_ERP) VALUES (?, ?, 1, 2, 12.5, 2.5, 'Bacon', 25, 25, 8)", ID, ID);
        jdbc.update("INSERT INTO PDV_TOTAL_TIPO_PAGAMENTO (ID_PDV_VENDA_CABECALHO, ID_PDV_TIPO_PAGAMENTO, VALOR) VALUES (?, 1, 25)", ID);
    }

    @AfterEach
    void desfazer() throws SQLException {
        try {
            conexao.getConnection().rollback();
        } finally {
            conexao.destroy();
        }
    }

    @Test
    void montaAVendaComOperadorCaixaVendedorItensEPagamentos() {
        Map<String, Object> venda = new MontadorPayloadErp(jdbc, 1L).venda(ID);

        assertThat(venda).containsEntry("pdvOperadorNome", "montador.teste")
                .containsEntry("pdvCaixaNome", "CAIXA TESTE MONTADOR")
                .containsEntry("vendedorId", 7L)
                .containsEntry("dataHoraVenda", "2026-01-02T10:11:12")
                .containsEntry("situacao", "F");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itens = (List<Map<String, Object>>) venda.get("itens");
        assertThat(itens).singleElement().satisfies(item -> {
            assertThat(item).containsEntry("produtoId", ID);
            assertThat(item).containsEntry("textoOpcoes", "Bacon").containsEntry("vendedorId", 8L);
            assertThat((BigDecimal) item.get("valorUnitario")).isEqualByComparingTo("12.5");
        });
        assertThat((List<?>) venda.get("pagamentos")).hasSize(1);
    }
}
