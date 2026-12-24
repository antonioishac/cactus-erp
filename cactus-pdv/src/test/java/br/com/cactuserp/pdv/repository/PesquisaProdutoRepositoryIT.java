package br.com.cactuserp.pdv.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.service.ProdutoService;
import br.com.cactuserp.pdv.service.dto.PesquisarProdutoDTO;
import br.com.cactuserp.pdv.service.dto.ResultadoPesquisaProduto;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas da tela de pesquisa (F11) no schema de teste {@code cactus_pdv_e2e} (nunca o real), em transação
 * REVERTIDA. Protege: LIMIT (nunca carrega tudo), índices da V8, resolução de código (GTIN → balança → null),
 * "vendido por peso", produto inativo fora da lista e entrada com caracteres especiais.
 * O limite de queries (sem N+1) está em {@link #pesquisaNaoFazNMaisUm()}.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
@Transactional
class PesquisaProdutoRepositoryIT {

    @Autowired ProdutoService service;
    @Autowired JdbcTemplate jdbc;

    private int seq;
    private long subgrupo, tipo, grupoTributario;

    @BeforeEach
    void massa() {
        for (String sigla : List.of("UN", "KG", "LT")) { // o schema de teste pode não ter todas (rollback desfaz)
            jdbc.update("INSERT INTO PRODUTO_UNIDADE (SIGLA, DESCRICAO, PODE_FRACIONAR) SELECT ?, 'teste', 'N' FROM DUAL "
                    + "WHERE NOT EXISTS (SELECT 1 FROM PRODUTO_UNIDADE WHERE SIGLA = ?)", sigla, sigla);
        }
        // cadastros base próprios: o schema de teste pode estar vazio
        long grupo = novoId("INSERT INTO PRODUTO_GRUPO () VALUES ()");
        subgrupo = novoId("INSERT INTO PRODUTO_SUBGRUPO (ID_PRODUTO_GRUPO) VALUES (" + grupo + ")");
        tipo = novoId("INSERT INTO PRODUTO_TIPO () VALUES ()");
        grupoTributario = novoId("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO () VALUES ()");
        for (int i = 1; i <= 120; i++) inserir("ZQXLOTE item " + i, "ZQ-" + i, null, "UN", "A");
        inserir("Banana Zqxnanica", null, null, "KG", "A");                 // pesado, sem código
        inserir("Balanca Zqxmaca", null, 880011, "KG", "A");                // código de balança
        inserir("Refrigerante Zqxlata", "7891230000011", null, "UN", "A");  // GTIN
        inserir("Oleo Zqxsoja", "7891230000028", null, "LT", "A");          // fracionável, não pesável
        inserir("Inativo Zqxfantasma", "7891230000035", null, "UN", "I");   // fora da lista
    }

    private long novoId(String insert) {
        jdbc.update(insert);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void inserir(String nome, String gtin, Integer balanca, String sigla, String situacao) {
        jdbc.update("INSERT INTO PRODUTO (ID_PRODUTO_UNIDADE, ID_PRODUTO_SUBGRUPO, ID_PRODUTO_TIPO, ID_TRIBUT_GRUPO_TRIBUTARIO, "
                        + "NOME, DESCRICAO, GTIN, CODIGO_BALANCA, CODIGO_INTERNO, VALOR_VENDA, SITUACAO) "
                        + "VALUES ((SELECT MIN(ID) FROM PRODUTO_UNIDADE WHERE SIGLA = ?), ?, ?, ?, ?, ?, ?, ?, ?, 3.50, ?)",
                sigla, subgrupo, tipo, grupoTributario, nome, nome, gtin, balanca, "ZQT" + (++seq), situacao);
    }

    @Test
    void filtroVazioDevolveNoMaximoOLimiteETrunca() {
        ResultadoPesquisaProduto r = service.pesquisar(null, 50);
        assertThat(r.itens()).hasSize(50);
        assertThat(r.truncado()).isTrue();
    }

    @Test
    void buscaPorNomeLimitaEMarcaTruncado() {
        ResultadoPesquisaProduto r = service.pesquisar("zqxlote", 50);
        assertThat(r.itens()).hasSize(50);
        assertThat(r.truncado()).isTrue();
    }

    /** SELECTs executados pela conexão da transação (mesma sessão MySQL) — conta TUDO, inclusive JDBC puro. */
    private long selects() {
        return Long.parseLong(jdbc.queryForMap("SHOW SESSION STATUS LIKE 'Com_select'").get("Value").toString());
    }

    @Test
    void pesquisaNaoFazNMaisUm() {
        long antes = selects();
        service.pesquisar(null, 50);
        assertThat(selects() - antes).isEqualTo(1); // antes: 1 findAll + 1 findById da unidade POR PRODUTO

        antes = selects();
        service.pesquisar("zqxlote", 50);
        // FULLTEXT (+ LIKE se o índice ainda não vê a linha não commitada): nunca uma query por linha
        assertThat(selects() - antes).isLessThanOrEqualTo(2);

        antes = selects();
        service.pesquisar("7891230000011", 50);
        assertThat(selects() - antes).isLessThanOrEqualTo(3);
    }

    @Test
    void produtoPesadoSemCodigoContinuaListadoEPorPeso() {
        PesquisarProdutoDTO dto = service.pesquisar("zqxnanica", 50).itens().get(0);
        assertThat(dto.codigo()).isNull();
        assertThat(dto.semCodigoResolvivel()).isTrue();
        assertThat(dto.vendidoPorPeso()).isTrue();
        assertThat(dto.unidade()).isEqualTo("KG");
    }

    @Test
    void codigoVoltaGtinSenaoBalanca() {
        assertThat(service.pesquisar("zqxmaca", 50).itens().get(0).codigo()).isEqualTo("880011");
        PesquisarProdutoDTO refri = service.pesquisar("zqxlata", 50).itens().get(0);
        assertThat(refri.codigo()).isEqualTo("7891230000011");
        assertThat(refri.vendidoPorPeso()).isFalse();
    }

    @Test
    void litroNaoEhPorPeso() {
        assertThat(service.pesquisar("zqxsoja", 50).itens().get(0).vendidoPorPeso()).isFalse();
    }

    @Test
    void produtoInativoNaoApareceEmNenhumCaminho() {
        assertThat(service.pesquisar("zqxfantasma", 50).itens()).isEmpty();
        assertThat(service.pesquisar("7891230000035", 50).itens()).isEmpty();
    }

    @Test
    void buscaPorGtinPrefixoECodigoDeBalanca() {
        assertThat(service.pesquisar("7891230000011", 50).itens()).extracting(PesquisarProdutoDTO::descricao)
                .containsExactly("Refrigerante Zqxlata");
        assertThat(service.pesquisar("78912300000", 50).itens()).extracting(PesquisarProdutoDTO::descricao)
                .contains("Refrigerante Zqxlata", "Oleo Zqxsoja").doesNotContain("Inativo Zqxfantasma");
        assertThat(service.pesquisar("880011", 50).itens()).extracting(PesquisarProdutoDTO::descricao)
                .containsExactly("Balanca Zqxmaca");
    }

    @Test
    void buscaPeloCodigoDeEmbalagem() {
        jdbc.update("INSERT INTO PRODUTO_CODIGO_BARRAS (ID_PRODUTO, CODIGO, FATOR) "
                + "SELECT ID, '17891230000018', 12 FROM PRODUTO WHERE GTIN = '7891230000011'");
        assertThat(service.pesquisar("17891230000018", 50).itens())
                .extracting(PesquisarProdutoDTO::descricao, PesquisarProdutoDTO::codigo)
                .containsExactly(org.assertj.core.api.Assertions.tuple("Refrigerante Zqxlata", "17891230000018"));
    }

    @Test
    void meioDePalavraCaiNoLikeEAindaAcha() {
        assertThat(service.pesquisar("xlata", 50).itens()).extracting(PesquisarProdutoDTO::descricao)
                .contains("Refrigerante Zqxlata");
    }

    @Test
    void caracteresEspeciaisNaoQuebramNemViramCuringa() {
        assertThat(service.pesquisar("%", 50).itens()).isEmpty();
        assertThat(service.pesquisar("-+()\"@*", 50).itens()).isEmpty();
        assertThat(service.pesquisar("zqxlata_", 50).itens()).isEmpty(); // '_' é literal
    }

    @Test
    void indicesDaPesquisaExistem() {
        List<String> idx = jdbc.queryForList("SELECT DISTINCT index_name FROM information_schema.statistics "
                + "WHERE table_schema = DATABASE() AND table_name = 'PRODUTO'", String.class);
        assertThat(idx).contains("IDX_PRODUTO_GTIN", "IDX_PRODUTO_CODIGO_BALANCA", "IDX_PRODUTO_CODIGO_INTERNO",
                "FT_PRODUTO_BUSCA");
    }
}
