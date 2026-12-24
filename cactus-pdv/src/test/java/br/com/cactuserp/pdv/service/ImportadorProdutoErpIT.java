package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importação de produto do ERP no schema de teste {@code cactus_pdv_e2e} (nunca o real), em transação REVERTIDA.
 * Cobre o que impedia o produto do ERP de aparecer no caixa: produto da massa de teste do PDV com o mesmo GTIN
 * (agora vinculado em vez de duplicado), ausência dos padrões {@code cactus.pdv.sync.produto.*} (agora há reserva) e a
 * faixa de quantidade/promoção chegando com todas as colunas e sendo aplicada pelo {@link FaixaPrecoService}.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}"})
@Transactional
class ImportadorProdutoErpIT {

    private static final long ID_ERP = 9_000_001L;
    private static final String GTIN = "7890000009990";

    @Autowired ImportadorCadastroErp importador;
    @Autowired FaixaPrecoService faixaPrecoService;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired JdbcTemplate jdbc;

    @Test
    void produtoDaMassaDoPdvComMesmoGtinEVinculadoENaoDuplicadoEAsFaixasChegamEValem() throws Exception {
        // Produto "da massa de teste do PDV": mesmo GTIN, sem vínculo com o ERP, preço diferente.
        // Cadastros mínimos próprios do teste (o schema de teste pode estar vazio); a transação é revertida.
        jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) VALUES ('TIPO IT')");
        jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) VALUES ('GRUPO IT')");
        importador.importarProduto(new ObjectMapper().readTree(
                "{\"id\": 9000002, \"nome\": \"BASE IT\", \"produtoUnidadeSigla\": \"UN\", \"situacao\": \"ATIVO\"}"));
        jdbc.update("INSERT INTO PRODUTO (ID_PRODUTO_UNIDADE, ID_PRODUTO_SUBGRUPO, ID_PRODUTO_TIPO, ID_TRIBUT_GRUPO_TRIBUTARIO, "
                + "NOME, VALOR_VENDA, GTIN) SELECT ID_PRODUTO_UNIDADE, ID_PRODUTO_SUBGRUPO, ID_PRODUTO_TIPO, "
                + "ID_TRIBUT_GRUPO_TRIBUTARIO, 'MASSA TESTE PDV', 1.00, ? FROM PRODUTO WHERE ID_ERP = 9000002", GTIN);
        Long idLocal = jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE GTIN = ?", Long.class, GTIN);

        LocalDate hoje = LocalDate.now();
        JsonNode payload = new ObjectMapper().readTree("""
                {"id": %d, "gtin": "%s", "codigoInterno": "ERP-9000001", "nome": "Produto do ERP com atacado", "descricaoPdv": "PROD ERP",
                 "produtoUnidadeSigla": "UN", "valorVenda": 10.00, "valorCompra": 5.00, "valorCusto": 5.00, "ncmCodigo": "22021000",
                 "situacao": "ATIVO", "quantidadeEstoque": 0, "cstIbsCbsPadrao": "200", "classificacaoIbsCbsPadrao": "200025",
                 "percentualReducaoIbsPadrao": 60, "percentualReducaoCbsPadrao": 100,
                 "codigosBarras": [{"codigo": "17890000009997", "fator": 12}],
                 "faixasPreco": [
                   {"quantidadeMinima": 6, "valorUnitario": 8.50, "rotulo": "ATACADO 6+", "situacao": "ATIVO"},
                   {"quantidadeMinima": 12, "valorUnitario": 7.00, "rotulo": "CAIXA 12+", "situacao": "ATIVO"},
                   {"quantidadeMinima": 1, "valorUnitario": 9.00, "rotulo": "PROMO", "dataInicio": "%s", "dataFim": "%s", "situacao": "ATIVO"},
                   {"quantidadeMinima": 1, "valorUnitario": 1.00, "rotulo": "VENCIDA", "dataInicio": "%s", "dataFim": "%s", "situacao": "ATIVO"},
                   {"quantidadeMinima": 3, "valorUnitario": 2.00, "rotulo": "INATIVA", "situacao": "INATIVO"}
                 ]}""".formatted(ID_ERP, GTIN, hoje.minusDays(1), hoje.plusDays(5), hoje.minusDays(30), hoje.minusDays(10)));

        importador.importarProduto(payload);
        importador.importarProduto(payload); // idempotente

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE GTIN = ?", Integer.class, GTIN))
                .as("um produto só por GTIN (sem duplicar)").isEqualTo(1);
        Map<String, Object> linha = jdbc.queryForMap("SELECT ID, ID_ERP, VALOR_VENDA, NOME FROM PRODUTO WHERE GTIN = ?", GTIN);
        assertThat(((Number) linha.get("ID")).longValue()).isEqualTo(idLocal);
        assertThat(((Number) linha.get("ID_ERP")).longValue()).isEqualTo(ID_ERP);
        assertThat((BigDecimal) linha.get("VALOR_VENDA")).isEqualByComparingTo("10.00");
        assertThat(linha.get("NOME")).isEqualTo("Produto do ERP com atacado");

        List<Map<String, Object>> faixas = jdbc.queryForList(
                "SELECT QUANTIDADE_MINIMA q, VALOR_UNITARIO v, ROTULO r, DATA_INICIO di, DATA_FIM df, ATIVO a FROM PRODUTO_FAIXA_PRECO "
                        + "WHERE ID_PRODUTO = ? ORDER BY ROTULO", idLocal);
        assertThat(faixas).hasSize(5);
        Map<String, Object> promo = faixas.stream().filter(f -> "PROMO".equals(f.get("r"))).findFirst().orElseThrow();
        assertThat(promo.get("di").toString()).isEqualTo(hoje.minusDays(1).toString());
        assertThat(promo.get("df").toString()).isEqualTo(hoje.plusDays(5).toString());
        assertThat(faixas.stream().filter(f -> "INATIVA".equals(f.get("r"))).findFirst().orElseThrow().get("a")).isEqualTo("N");

        assertThat(jdbc.queryForObject("SELECT FATOR FROM PRODUTO_CODIGO_BARRAS WHERE ID_PRODUTO = ? AND CODIGO = '17890000009997'",
                BigDecimal.class, idLocal)).isEqualByComparingTo("12");

        assertThat(jdbc.queryForObject("SELECT PERC_REDUCAO_IBS FROM PRODUTO WHERE ID = ?", BigDecimal.class, idLocal))
                .isEqualByComparingTo("60");

        // O caixa aplica: varejo, promoção vigente (preço 9,00 para qtd 1), atacado 6+, caixa 12+; vencida/inativa nunca.
        Produto produto = produtoRepo.findById(idLocal).orElseThrow();
        assertThat(faixaPrecoService.calcular(produto, new BigDecimal("1")).getPrecoUnitario()).isEqualByComparingTo("9.00");
        assertThat(faixaPrecoService.calcular(produto, new BigDecimal("3")).getPrecoUnitario()).isEqualByComparingTo("9.00");
        assertThat(faixaPrecoService.calcular(produto, new BigDecimal("6")).getPrecoUnitario()).isEqualByComparingTo("8.50");
        assertThat(faixaPrecoService.calcular(produto, new BigDecimal("12")).getRotulo()).isEqualTo("CAIXA 12+");
        assertThat(faixaPrecoService.calcular(produto, new BigDecimal("100")).getPrecoUnitario()).isEqualByComparingTo("7.00");
    }
}
