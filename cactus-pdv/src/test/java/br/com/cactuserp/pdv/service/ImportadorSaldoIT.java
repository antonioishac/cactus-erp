package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reconciliação do saldo do ERP com o ledger local, só no schema de teste {@code cactus_pdv_e2e} (nunca o real), numa
 * transação revertida. Fora do {@code mvn test} padrão (sufixo IT); precisa de {@code DB_PASSWORD}.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "cactus.pdv.sync.envio.a-partir-de=2026-01-01"})
@Transactional
class ImportadorSaldoIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    private long produtoComSaldo(long idErp, String saldo) throws Exception {
        jdbc.update("INSERT INTO PRODUTO_TIPO (CODIGO, DESCRICAO) VALUES ('99', 'Teste saldo')");
        jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('Teste saldo')");
        long tipo = jdbc.queryForObject("SELECT MAX(ID) FROM PRODUTO_TIPO", Long.class);
        long grupoTrib = jdbc.queryForObject("SELECT MAX(ID) FROM TRIBUT_GRUPO_TRIBUTARIO", Long.class);
        // produto vem pelo importador, com classificação do ERP (grupo/subgrupo criados por nome) e tipo por descrição
        var importadorComPadroes = new ImportadorCadastroErp(jdbc, "2026-01-01", null, tipo, grupoTrib);
        importadorComPadroes.importarProduto(json.readTree("""
                {"id":%d,"nome":"Produto saldo","produtoUnidadeSigla":"UN","valorVenda":10,"situacao":"ATIVO",
                 "produtoGrupoNome":"Grupo Teste Saldo","produtoSubgrupoNome":"Sub Teste Saldo","produtoTipoDescricao":"Teste saldo",
                 "quantidadeEstoque":%s,"faixasPreco":[]}""".formatted(idErp, saldo)));
        return jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP = ?", Long.class, idErp);
    }

    private BigDecimal estoque(long id) {
        return jdbc.queryForObject("SELECT QUANTIDADE_ESTOQUE FROM PRODUTO WHERE ID = ?", BigDecimal.class, id);
    }

    private void movimento(long produto, String tipo, String qtd, String anterior, String nova, Long statusEnvio) {
        jdbc.update("INSERT INTO ESTOQUE_MOVIMENTO (ID_PRODUTO, TIPO_MOVIMENTO, QUANTIDADE, QUANTIDADE_ANTERIOR, QUANTIDADE_NOVA, "
                + "DATA_MOVIMENTO, HORA_MOVIMENTO) VALUES (?,?,?,?,?,?,'10:00:00')", produto, tipo, qtd, anterior, nova, LocalDate.now());
        if (statusEnvio != null) {
            long id = jdbc.queryForObject("SELECT MAX(ID) FROM ESTOQUE_MOVIMENTO", Long.class);
            jdbc.update("INSERT INTO SINCRONIZACAO_ENVIO (TIPO_REGISTRO, ID_LOCAL, ID_ORIGEM, STATUS, DATA_CRIACAO) "
                    + "VALUES ('ESTOQUE_MOVIMENTO', ?, ?, 'E', NOW())", id, "T:EM:" + id);
        }
    }

    @Test
    void saldoDoErpSubstituiOLocalMasPreservaMovimentosAindaNaoAceitos() throws Exception {
        long produto = produtoComSaldo(910001L, "100");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO_SUBGRUPO WHERE NOME = 'Sub Teste Saldo'", Integer.class)).isEqualTo(1);

        // venda de 3 já aceita pelo ERP (não conta) e venda de 4 ainda pendente (conta); devolução pendente de 1
        movimento(produto, "S", "3", "100", "97", 1L);
        movimento(produto, "S", "4", "97", "93", null);
        movimento(produto, "D", "1", "93", "94", null);

        // o ERP recebeu uma compra: já inclui a venda de 3 (100 - 3 + 50)
        importador.importarSaldo(json.readTree("{\"produtoId\":910001,\"quantidadeDisponivel\":147}"));

        // 147 (ERP) - 4 (venda pendente) + 1 (devolução pendente) = 144
        assertThat(estoque(produto)).isEqualByComparingTo("144");
        // não gera movimento no ledger (seria reenviado ao ERP)
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ESTOQUE_MOVIMENTO WHERE ID_PRODUTO = ?", Integer.class, produto)).isEqualTo(3);
    }

    @Test
    void imagensDoErpViramUrlEPreservamArquivoLocal() throws Exception {
        long produto = produtoComSaldo(910002L, "1");
        jdbc.update("INSERT INTO PRODUTO_IMAGEM (ID_PRODUTO, CAMINHO, PRINCIPAL) VALUES (?, 'fotos/local.jpg', 'N')", produto);

        var reimportador = new ImportadorCadastroErp(jdbc, "2026-01-01", null, 1L, 1L);
        String corpo = """
                {"id":910002,"nome":"Produto saldo","produtoUnidadeSigla":"UN","valorVenda":10,"situacao":"ATIVO",
                 "produtoGrupoNome":"Grupo Teste Saldo","produtoSubgrupoNome":"Sub Teste Saldo","faixasPreco":[],
                 "imagens":[{"url":"https://cdn.exemplo/a.jpg","principal":true,"ordem":0,"situacao":"ATIVO"},
                            {"url":"https://cdn.exemplo/b.jpg","principal":false,"ordem":1,"situacao":"INATIVO"}]}""";
        reimportador.importarProduto(json.readTree(corpo));
        reimportador.importarProduto(json.readTree(corpo)); // repetir não duplica

        assertThat(jdbc.queryForList("SELECT CAMINHO FROM PRODUTO_IMAGEM WHERE ID_PRODUTO = ? ORDER BY ID", String.class, produto))
                .containsExactly("fotos/local.jpg", "https://cdn.exemplo/a.jpg");
        assertThat(jdbc.queryForObject("SELECT PRINCIPAL FROM PRODUTO_IMAGEM WHERE CAMINHO = 'https://cdn.exemplo/a.jpg'", String.class))
                .isEqualTo("S");
    }

    @Test
    void produtoDesconhecidoEIgnorado() throws Exception {
        importador.importarSaldo(json.readTree("{\"produtoId\":987654321,\"quantidadeDisponivel\":5}"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = 987654321", Integer.class)).isZero();
    }
}
