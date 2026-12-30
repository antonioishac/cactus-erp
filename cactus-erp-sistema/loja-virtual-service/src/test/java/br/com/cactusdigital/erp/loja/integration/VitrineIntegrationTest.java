package br.com.cactusdigital.erp.loja.integration;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** API pública da vitrine, sem token, com MySQL real: só expõe o que é ativo e não vaza dados fiscais/estoque. */
@Testcontainers
@SpringBootTest
class VitrineIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        // Limpeza total (as migrations semeiam dados de exemplo); FKs desligadas só nesta sessão de limpeza.
        jdbc.execute((java.sql.Connection c) -> {
            try (java.sql.Statement st = c.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String t : new String[] {"variante_atributo_valor", "variante_produto_loja", "produto_loja",
                        "atributo_categoria_opcao", "atributo_categoria", "categoria_loja", "loja"}) {
                    st.execute("DELETE FROM " + t);
                }
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });

        long ativa = loja("Loja Azul", "azul", "ATIVA", "A");
        loja("Loja Suspensa", "suspensa", "CANCELADA", "A");
        long outra = loja("Loja Verde", "verde", "ATIVA", "A");

        long camisas = categoria(ativa, "Camisas", "A");
        categoria(ativa, "Descontinuada", "I");
        long verdeCat = categoria(outra, "Verdes", "A");

        long camiseta = produto(ativa, camisas, "Camiseta Básica", "A");
        variante(camiseta, "CAM-P", "50.00", "40.00", "5", "A");
        variante(camiseta, "CAM-M", "55.00", null, "0", "A");
        variante(camiseta, "CAM-OLD", "10.00", null, "9", "I");
        produto(ativa, camisas, "Camiseta Oculta", "I");
        long vestido = produto(ativa, camisas, "Vestido Longo", "A");
        variante(vestido, "VES-U", "120.00", null, "0", "A");
        produto(outra, verdeCat, "Produto da Outra Loja", "A");
    }

    private long loja(String nome, String subdominio, String assinatura, String situacao) {
        jdbc.update("""
                INSERT INTO loja (nome, subdominio, situacao_assinatura, situacao, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, ?, NOW(6), NOW(6))
                """, nome, subdominio, assinatura, situacao);
        return jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
    }

    private long categoria(long lojaId, String nome, String situacao) {
        jdbc.update("""
                INSERT INTO categoria_loja (loja_id, nome, ordem, situacao, data_criacao, data_atualizacao)
                VALUES (?, ?, 0, ?, NOW(6), NOW(6))
                """, lojaId, nome, situacao);
        return jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
    }

    private long produto(long lojaId, long categoriaId, String nome, String situacao) {
        jdbc.update("""
                INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, situacao, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, ?, NOW(6), NOW(6))
                """, lojaId, categoriaId, nome, situacao);
        return jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
    }

    private void variante(long produtoId, String sku, String preco, String promocional, String estoque, String situacao) {
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, preco_promocional, estoque_quantidade,
                                                   ncm, situacao, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, ?, ?, '61091000', ?, NOW(6), NOW(6))
                """, produtoId, sku, preco, promocional, estoque, situacao);
    }

    @Test
    void facetasEFiltrosValemParaAMesmaVariante() throws Exception {
        long loja = jdbc.queryForObject("SELECT id FROM loja WHERE subdominio = 'azul'", Long.class);
        long camisas = jdbc.queryForObject("SELECT id FROM categoria_loja WHERE loja_id = ? AND nome = 'Camisas'", Long.class, loja);
        jdbc.update("INSERT INTO atributo_categoria (categoria_loja_id, nome, tipo, data_criacao, data_atualizacao) "
                + "VALUES (?, 'Tamanho', 'TEXTO', NOW(6), NOW(6))", camisas);
        long tamanho = jdbc.queryForObject("SELECT MAX(id) FROM atributo_categoria", Long.class);
        for (String[] par : new String[][] {{"CAM-P", "P"}, {"CAM-M", "M"}, {"VES-U", "M"}, {"CAM-OLD", "GG"}}) {
            jdbc.update("INSERT INTO variante_atributo_valor (variante_produto_loja_id, atributo_categoria_id, valor, data_criacao, data_atualizacao) "
                    + "SELECT id, ?, ?, NOW(6), NOW(6) FROM variante_produto_loja WHERE sku = ?", tamanho, par[1], par[0]);
        }
        String base = "/api/v1/vitrine/azul";

        mvc.perform(get(base + "/facetas"))
                .andExpect(jsonPath("$.precoMinimo", is(40.0)))
                .andExpect(jsonPath("$.precoMaximo", is(120.0)))
                .andExpect(jsonPath("$.atributos[0].nome", is("Tamanho")))
                .andExpect(jsonPath("$.atributos[0].valores", hasSize(2)))
                .andExpect(jsonPath("$.atributos[0].valores[0].valor", is("M")))
                .andExpect(jsonPath("$.atributos[0].valores[0].total", is(2)));

        mvc.perform(get(base + "/produtos?atributo=Tamanho:M&ordem=MAIOR_PRECO"))
                .andExpect(jsonPath("$.totalRegistros", is(2)))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Vestido Longo")));
        mvc.perform(get(base + "/produtos?ordem=MENOR_PRECO"))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Camiseta Básica")));
        // M existe e há estoque na camiseta, mas não na mesma variante
        mvc.perform(get(base + "/produtos?atributo=Tamanho:M&disponiveis=true"))
                .andExpect(jsonPath("$.totalRegistros", is(0)));
        mvc.perform(get(base + "/produtos?atributo=Tamanho:P&precoMaximo=45"))
                .andExpect(jsonPath("$.totalRegistros", is(1)));
        mvc.perform(get(base + "/produtos?precoMinimo=100"))
                .andExpect(jsonPath("$.totalRegistros", is(1)));
    }

    @Test
    void lojaAtivaEPublicaSemToken() throws Exception {
        mvc.perform(get("/api/v1/vitrine/azul"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome", is("Loja Azul")));
    }

    @Test
    void corDaMarcaApareceNaVitrine() throws Exception {
        jdbc.update("UPDATE loja SET cor_primaria = '#aa3366' WHERE subdominio = 'azul'");
        mvc.perform(get("/api/v1/vitrine/azul"))
                .andExpect(jsonPath("$.corPrimaria", is("#aa3366")));
    }

    @Test
    void subdominioEhCaseInsensitive() throws Exception {
        mvc.perform(get("/api/v1/vitrine/AZUL")).andExpect(status().isOk());
    }

    @Test
    void lojaComAssinaturaCanceladaOuInexistenteRetorna404() throws Exception {
        mvc.perform(get("/api/v1/vitrine/suspensa")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/vitrine/nao-existe")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/vitrine/suspensa/produtos")).andExpect(status().isNotFound());
    }

    @Test
    void categoriasListamSoAsAtivasDaLoja() throws Exception {
        mvc.perform(get("/api/v1/vitrine/azul/categorias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome", is("Camisas")));
    }

    @Test
    void produtosListamSoAtivosDaLojaComPrecoAPartirDeEDisponibilidade() throws Exception {
        mvc.perform(get("/api/v1/vitrine/azul/produtos").param("sort", "nome,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo", hasSize(2)))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Camiseta Básica")))
                .andExpect(jsonPath("$.conteudo[0].precoAPartirDe", is(40.0)))
                .andExpect(jsonPath("$.conteudo[0].disponivel", is(true)))
                .andExpect(jsonPath("$.conteudo[0].variantes", hasSize(2)))
                .andExpect(jsonPath("$.conteudo[1].nome", is("Vestido Longo")))
                .andExpect(jsonPath("$.conteudo[1].disponivel", is(false)));
    }

    @Test
    void buscaPorNomeFiltraSemDistinguirMaiusculas() throws Exception {
        mvc.perform(get("/api/v1/vitrine/azul/produtos").param("busca", "VESTIDO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Vestido Longo")));
    }

    @Test
    void respostaNaoVazaDadosFiscaisNemQuantidadesDeEstoque() throws Exception {
        mvc.perform(get("/api/v1/vitrine/azul/produtos"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("ncm"))))
                .andExpect(content().string(not(containsString("csosn"))))
                .andExpect(content().string(not(containsString("estoque"))))
                .andExpect(content().string(not(containsString("gtin"))));
    }

    @Test
    void produtoDeOutraLojaOuInativoRetorna404() throws Exception {
        long daOutra = jdbc.queryForObject("SELECT id FROM produto_loja WHERE nome = 'Produto da Outra Loja'", Long.class);
        long inativo = jdbc.queryForObject("SELECT id FROM produto_loja WHERE nome = 'Camiseta Oculta'", Long.class);
        mvc.perform(get("/api/v1/vitrine/azul/produtos/" + daOutra)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/vitrine/azul/produtos/" + inativo)).andExpect(status().isNotFound());
    }

    @Test
    void produtoAtivoRetornaDetalheComVariantesAtivas() throws Exception {
        long id = jdbc.queryForObject("SELECT id FROM produto_loja WHERE nome = 'Camiseta Básica'", Long.class);
        mvc.perform(get("/api/v1/vitrine/azul/produtos/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantes", hasSize(2)));
    }

    @Test
    void escritaNaVitrineNaoEhPublica() throws Exception {
        mvc.perform(post("/api/v1/vitrine/azul/produtos")).andExpect(status().isUnauthorized());
    }

    @Autowired jakarta.persistence.EntityManagerFactory emf;

    @Test
    void paginaDaVitrineNaoConsultaPorProdutoNemPorVariante() throws Exception {
        long azul = jdbc.queryForObject("SELECT id FROM loja WHERE subdominio = 'azul'", Long.class);
        long cat = categoria(azul, "Volume", "A");
        jdbc.update("INSERT INTO atributo_categoria (categoria_loja_id, nome, tipo, data_criacao, data_atualizacao) VALUES (?, 'Cor', 'TEXTO', NOW(6), NOW(6))", cat);
        long atributo = jdbc.queryForObject("SELECT MAX(id) FROM atributo_categoria", Long.class);
        for (int i = 0; i < 20; i++) {
            long p = produto(azul, cat, "Item " + i, "A");
            for (int v = 0; v < 3; v++) {
                variante(p, "V" + i + "-" + v, "10.00", null, "1", "A");
                jdbc.update("INSERT INTO variante_atributo_valor (variante_produto_loja_id, atributo_categoria_id, valor, data_criacao, data_atualizacao) "
                        + "VALUES ((SELECT MAX(id) FROM variante_produto_loja), ?, 'Azul', NOW(6), NOW(6))", atributo);
            }
        }
        var estatisticas = emf.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        mvc.perform(get("/api/v1/vitrine/azul/produtos").param("size", "20")).andExpect(status().isOk());
        long consultas = estatisticas.getPrepareStatementCount();
        System.out.println("SQL vitrine (20 produtos x 3 variantes): " + consultas);
        org.assertj.core.api.Assertions.assertThat(consultas).isLessThan(25);
    }
}
