package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prova ponta a ponta: o produto criado no ERP com faixas de preço ({@code PROVA_GTIN}) é puxado do
 * sincronizacao-service ao vivo para o schema de teste {@code cactus_pdv_e2e} (transação REVERTIDA) e o caixa aplica a
 * faixa. Precisa do ERP no ar (8087 + 8081 + 8082) e de um servidor de token em {@code PROVA_TOKEN_URL} (com o client da
 * loja em {@code CACTUS_SYNC_CLIENT_ID}/{@code _SECRET}).
 */
@EnabledIfEnvironmentVariable(named = "PROVA_GTIN", matches = ".+")
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "cactus.pdv.sync.habilitado=true",
        "cactus.pdv.sync.erp-url=http://localhost:8087",
        "cactus.pdv.sync.token-url=${PROVA_TOKEN_URL}",
        "cactus.pdv.sync.loja-id=1",
        "cactus.pdv.sync.client-id=${CACTUS_SYNC_CLIENT_ID:prova}",
        "cactus.pdv.sync.client-secret=${CACTUS_SYNC_CLIENT_SECRET:prova}"})
@Transactional
class ProvaSincronizacaoProdutoFaixaIT {

    @Autowired SincronizacaoPullService pull;
    @Autowired FaixaPrecoService faixaPrecoService;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired JdbcTemplate jdbc;

    @Test
    void produtoComFaixaCriadoNoErpChegaAoPdvEOCaixaAplica() {
        String gtin = System.getenv("PROVA_GTIN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE GTIN = ?", Integer.class, gtin)).isZero();

        pull.executar();

        assertThat(jdbc.queryForList("SELECT ENTIDADE, ULTIMO_ERRO FROM SINCRONIZACAO_CURSOR WHERE ULTIMO_ERRO IS NOT NULL AND ENTIDADE IN ('PRODUTO','FORMA_PAGAMENTO','CLIENTE')")).isEmpty();
        Map<String, Object> linha = jdbc.queryForMap("SELECT ID, ID_ERP, NOME, VALOR_VENDA FROM PRODUTO WHERE GTIN = ?", gtin);
        System.out.println("PROVA produto no PDV: " + linha);
        List<Map<String, Object>> faixas = jdbc.queryForList("SELECT QUANTIDADE_MINIMA, VALOR_UNITARIO, ROTULO, DATA_INICIO, DATA_FIM, ATIVO "
                + "FROM PRODUTO_FAIXA_PRECO WHERE ID_PRODUTO = ? ORDER BY QUANTIDADE_MINIMA", linha.get("ID"));
        System.out.println("PROVA faixas no PDV: " + faixas);
        assertThat(faixas).hasSize(2);

        Produto produto = produtoRepo.findById(((Number) linha.get("ID")).longValue()).orElseThrow();
        var umaUnidade = faixaPrecoService.calcular(produto, BigDecimal.ONE);
        var seis = faixaPrecoService.calcular(produto, new BigDecimal("6"));
        System.out.println("PROVA caixa: qtd 1 -> " + umaUnidade.getPrecoUnitario() + " (" + umaUnidade.getRotulo() + "); qtd 6 -> "
                + seis.getPrecoUnitario() + " (" + seis.getRotulo() + ")");
        assertThat(umaUnidade.getPrecoUnitario()).isEqualByComparingTo("9.00");
        assertThat(seis.getPrecoUnitario()).isEqualByComparingTo("8.50");
    }
}
