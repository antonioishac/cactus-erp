package br.com.cactusdigital.erp.loja.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Vitrine v2 (API pública) com MySQL real: item enriquecido, filtros, ordenações, facetas, autocomplete, relacionados,
 * avaliações e frete sem carrinho.
 */
@Testcontainers
@SpringBootTest
class VitrineV2IntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    static final String BASE = "/api/v1/vitrine/mega";

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    long loja, eletro, celulares, moda;
    long smartphone, fone, camiseta, calca;
    long smartPreto, smartAzul, foneVar, camisetaVar, calcaVar;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.execute((java.sql.Connection c) -> {
            try (java.sql.Statement st = c.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String t : new String[] {"avaliacao_produto", "item_pedido", "pedido", "cliente_loja", "variante_atributo_valor",
                        "variante_produto_loja", "produto_loja", "atributo_categoria_opcao", "atributo_categoria", "categoria_loja", "loja"}) {
                    st.execute("DELETE FROM " + t);
                }
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });
        loja = insere("INSERT INTO loja (nome, subdominio, situacao_assinatura, situacao, frete_gratis_acima, data_criacao, data_atualizacao) "
                + "VALUES ('Mega', 'mega', 'ATIVA', 'A', 500, NOW(6), NOW(6))");
        long outraLoja = insere("INSERT INTO loja (nome, subdominio, situacao_assinatura, situacao, data_criacao, data_atualizacao) "
                + "VALUES ('Outra', 'outra', 'ATIVA', 'A', NOW(6), NOW(6))");
        eletro = categoria(loja, "Eletrônicos", null);
        celulares = categoria(loja, "Celulares", eletro);
        moda = categoria(loja, "Moda", null);
        long catOutra = categoria(outraLoja, "Outras", null);

        smartphone = produto(loja, categoria(loja, "Premium", celulares), "Smartphone Galaxy Pro", "Samsung");
        fone = produto(loja, eletro, "Fone Café Bluetooth", "JBL");
        camiseta = produto(loja, moda, "Camiseta Azul", "Hering");
        calca = produto(loja, moda, "Calça Jeans", "Levis");
        produto(outraLoja, catOutra, "Smartphone da Outra Loja", "Samsung");
        jdbc.update("UPDATE produto_loja SET data_criacao = DATE_SUB(NOW(6), INTERVAL 60 DAY) WHERE id = ?", calca);

        long cor = insere("INSERT INTO atributo_categoria (categoria_loja_id, nome, tipo, data_criacao, data_atualizacao) "
                + "VALUES (" + celulares + ", 'Cor', 'TEXTO', NOW(6), NOW(6))");
        smartPreto = variante(smartphone, "SM-P", "1000.00", "800.00", "5");
        smartAzul = variante(smartphone, "SM-A", "1000.00", null, "2");
        foneVar = variante(fone, "FO-1", "150.00", null, "3");
        camisetaVar = variante(camiseta, "CA-1", "50.00", "35.00", "0");
        calcaVar = variante(calca, "CJ-1", "200.00", null, "4");
        jdbc.update("INSERT INTO variante_atributo_valor (variante_produto_loja_id, atributo_categoria_id, valor, data_criacao, data_atualizacao) "
                + "VALUES (?, ?, 'Preto', NOW(6), NOW(6)), (?, ?, 'Azul', NOW(6), NOW(6))", smartPreto, cor, smartAzul, cor);

        long ana = insere("INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (" + loja
                + ", 'Ana Silva', 'ana@x.com', NOW(6), NOW(6))");
        long beto = insere("INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (" + loja
                + ", 'Beto Souza', 'beto@x.com', NOW(6), NOW(6))");
        avaliacao(smartphone, ana, 5, "Excelente");
        avaliacao(smartphone, beto, 4, "Bom");
        avaliacao(fone, ana, 3, "Ok");
        // Pedido pago: Smartphone 1, Fone 2, Calça 5. Cancelado (não conta): Camiseta 99.
        long pago = pedido(loja, ana, "PAGO");
        item(pago, smartPreto, 1);
        item(pago, foneVar, 2);
        item(pago, calcaVar, 5);
        long cancelado = pedido(loja, beto, "CANCELADO");
        item(cancelado, camisetaVar, 99);
    }

    @Test
    void itemDaListagemTrazPrecoDePorDescontoNotaMarcaCoresESelos() throws Exception {
        mvc.perform(get(BASE + "/produtos?busca=smartphone"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRegistros", is(1)))
                .andExpect(jsonPath("$.conteudo[0].marca", is("Samsung")))
                .andExpect(jsonPath("$.conteudo[0].precoDe", is(1000.0)))
                .andExpect(jsonPath("$.conteudo[0].precoAPartirDe", is(800.0)))
                .andExpect(jsonPath("$.conteudo[0].descontoPercentual", is(20)))
                .andExpect(jsonPath("$.conteudo[0].emPromocao", is(true)))
                .andExpect(jsonPath("$.conteudo[0].novo", is(true)))
                .andExpect(jsonPath("$.conteudo[0].freteGratis", is(true)))
                .andExpect(jsonPath("$.conteudo[0].notaMedia", is(4.5)))
                .andExpect(jsonPath("$.conteudo[0].totalAvaliacoes", is(2)))
                .andExpect(jsonPath("$.conteudo[0].vendidos", is(1)))
                .andExpect(jsonPath("$.conteudo[0].cores", containsInAnyOrder("Preto", "Azul")))
                .andExpect(jsonPath("$.conteudo[0].atributosResumo.Cor", hasSize(2)));
        mvc.perform(get(BASE + "/produtos?busca=jeans"))
                .andExpect(jsonPath("$.conteudo[0].novo", is(false)))
                .andExpect(jsonPath("$.conteudo[0].emPromocao", is(false)))
                .andExpect(jsonPath("$.conteudo[0].precoDe", nullValue()))
                .andExpect(jsonPath("$.conteudo[0].freteGratis", is(false)))
                .andExpect(jsonPath("$.conteudo[0].vendidos", is(5)));
    }

    @Test
    void filtrosCombinam() throws Exception {
        // Categoria pai inclui as filhas; múltiplas categorias são união.
        nomes("/produtos?categoriaId=" + eletro + "&ordem=NOME", "Fone Café Bluetooth", "Smartphone Galaxy Pro");
        nomes("/produtos?categoriaId=" + celulares + "&categoriaId=" + moda + "&ordem=NOME",
                "Calça Jeans", "Camiseta Azul", "Smartphone Galaxy Pro");
        nomes("/produtos?marca=Levis&marca=JBL&ordem=NOME", "Calça Jeans", "Fone Café Bluetooth");
        nomes("/produtos?notaMinima=4", "Smartphone Galaxy Pro");
        nomes("/produtos?notaMinima=3&ordem=MELHOR_AVALIADOS", "Smartphone Galaxy Pro", "Fone Café Bluetooth");
        nomes("/produtos?promocao=true&ordem=NOME", "Camiseta Azul", "Smartphone Galaxy Pro");
        nomes("/produtos?freteGratis=true", "Smartphone Galaxy Pro");
        nomes("/produtos?disponiveis=true&categoriaId=" + moda, "Calça Jeans");
        nomes("/produtos?precoMinimo=100&precoMaximo=250&ordem=NOME", "Calça Jeans", "Fone Café Bluetooth");
        nomes("/produtos?atributo=Cor:Azul", "Smartphone Galaxy Pro");
        nomes("/produtos?atributo=Cor:Verde");
        // O limite de nota rejeita valor fora de 1..5.
        mvc.perform(get(BASE + "/produtos?notaMinima=9")).andExpect(status().is4xxClientError());
    }

    @Test
    void buscaIgnoraAcentoMaiusculaECoringaEProcuraEmMarcaECategoria() throws Exception {
        nomes("/produtos?busca=CAFE", "Fone Café Bluetooth");
        nomes("/produtos?busca=calca", "Calça Jeans");
        nomes("/produtos?busca=samsung", "Smartphone Galaxy Pro");
        nomes("/produtos?busca=moda&ordem=NOME", "Calça Jeans", "Camiseta Azul");
        nomes("/produtos?busca=camiseta azul", "Camiseta Azul");
        nomes("/produtos?busca=%25");
        nomes("/produtos?busca=_");
    }

    @Test
    void ordenacoes() throws Exception {
        ordem("MAIS_VENDIDOS", "Calça Jeans", "Fone Café Bluetooth", "Smartphone Galaxy Pro", "Camiseta Azul");
        ordem("MENOR_PRECO", "Camiseta Azul", "Fone Café Bluetooth", "Calça Jeans", "Smartphone Galaxy Pro");
        ordem("MAIOR_PRECO", "Smartphone Galaxy Pro", "Calça Jeans", "Fone Café Bluetooth", "Camiseta Azul");
        ordem("MELHOR_AVALIADOS", "Smartphone Galaxy Pro", "Fone Café Bluetooth", "Calça Jeans", "Camiseta Azul");
        ordem("MAIOR_DESCONTO", "Camiseta Azul", "Smartphone Galaxy Pro", "Calça Jeans", "Fone Café Bluetooth");
        ordem("NOME", "Calça Jeans", "Camiseta Azul", "Fone Café Bluetooth", "Smartphone Galaxy Pro");
        // Lançamentos: a calça tem 60 dias, vai por último.
        mvc.perform(get(BASE + "/produtos?ordem=LANCAMENTOS")).andExpect(jsonPath("$.conteudo[3].nome", is("Calça Jeans")));
        // Relevância sem busca = mais vendidos; com busca, quem começa com o termo vem antes.
        mvc.perform(get(BASE + "/produtos")).andExpect(jsonPath("$.conteudo[0].nome", is("Calça Jeans")));
        jdbc.update("UPDATE produto_loja SET nome = 'Capa para Smartphone' WHERE id = ?", fone);
        mvc.perform(get(BASE + "/produtos?busca=smartphone"))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Smartphone Galaxy Pro")))
                .andExpect(jsonPath("$.conteudo[1].nome", is("Capa para Smartphone")));
    }

    @Test
    void paginacaoTrazOTotal() throws Exception {
        mvc.perform(get(BASE + "/produtos?size=3&page=1&ordem=NOME"))
                .andExpect(jsonPath("$.totalRegistros", is(4)))
                .andExpect(jsonPath("$.totalPaginas", is(2)))
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].nome", is("Smartphone Galaxy Pro")));
    }

    @Test
    void facetasComContagens() throws Exception {
        mvc.perform(get(BASE + "/facetas"))
                .andExpect(jsonPath("$.totalProdutos", is(4)))
                .andExpect(jsonPath("$.precoMinimo", is(35.0)))
                .andExpect(jsonPath("$.precoMaximo", is(1000.0)))
                .andExpect(jsonPath("$.emPromocao", is(2)))
                .andExpect(jsonPath("$.freteGratis", is(1)))
                .andExpect(jsonPath("$.disponiveis", is(3)))
                .andExpect(jsonPath("$.categorias[?(@.nome=='Eletrônicos')].total", contains(2)))
                .andExpect(jsonPath("$.categorias[?(@.nome=='Celulares')].total", contains(1)))
                .andExpect(jsonPath("$.categorias[?(@.nome=='Moda')].total", contains(2)))
                .andExpect(jsonPath("$.marcas", hasSize(4)))
                .andExpect(jsonPath("$.atributos[0].nome", is("Cor")))
                .andExpect(jsonPath("$.atributos[0].valores", hasSize(2)))
                .andExpect(jsonPath("$.notas[0].estrelasOuMais", is(4)))
                .andExpect(jsonPath("$.notas[0].total", is(1)))
                .andExpect(jsonPath("$.notas[2].estrelasOuMais", is(2)))
                .andExpect(jsonPath("$.notas[2].total", is(2)));
        // Facetas seguem categoria e busca.
        mvc.perform(get(BASE + "/facetas?categoriaId=" + moda))
                .andExpect(jsonPath("$.totalProdutos", is(2)))
                .andExpect(jsonPath("$.precoMinimo", is(35.0)))
                .andExpect(jsonPath("$.precoMaximo", is(200.0)))
                .andExpect(jsonPath("$.marcas", hasSize(2)))
                .andExpect(jsonPath("$.atributos", empty()));
        mvc.perform(get(BASE + "/facetas?busca=cafe")).andExpect(jsonPath("$.totalProdutos", is(1)));
    }

    @Test
    void sugestoesDeBusca() throws Exception {
        mvc.perform(get(BASE + "/busca/sugestoes?q=cAFé"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.produtos", hasSize(1)))
                .andExpect(jsonPath("$.produtos[0].nome", is("Fone Café Bluetooth")))
                .andExpect(jsonPath("$.produtos[0].preco", is(150.0)));
        mvc.perform(get(BASE + "/busca/sugestoes?q=cel"))
                .andExpect(jsonPath("$.categorias[0].nome", is("Celulares")));
        mvc.perform(get(BASE + "/busca/sugestoes?q=SAMS"))
                .andExpect(jsonPath("$.marcas[0]", is("Samsung")))
                .andExpect(jsonPath("$.produtos", hasSize(1)));
        mvc.perform(get(BASE + "/busca/sugestoes?q=s"))
                .andExpect(jsonPath("$.produtos", empty()))
                .andExpect(jsonPath("$.categorias", empty()));
        mvc.perform(get(BASE + "/busca/sugestoes")).andExpect(status().isOk()).andExpect(jsonPath("$.produtos", empty()));
        // Não vaza a outra loja.
        mvc.perform(get(BASE + "/busca/sugestoes?q=outra")).andExpect(jsonPath("$.produtos", empty()));
        mvc.perform(get("/api/v1/vitrine/inexistente/busca/sugestoes?q=ab")).andExpect(status().isNotFound());
    }

    @Test
    void relacionadosMaisVendidosEQuemComprouTambem() throws Exception {
        // Fone (Eletrônicos) → o celular entra pela subcategoria; o próprio produto não aparece.
        mvc.perform(get(BASE + "/produtos/" + fone + "/relacionados"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome", is("Smartphone Galaxy Pro")));
        // Smartphone e Fone saíram juntos com a Calça no pedido pago.
        mvc.perform(get(BASE + "/produtos/" + smartphone + "/quem-comprou-tambem"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].nome", containsInAnyOrder("Fone Café Bluetooth", "Calça Jeans")));
        // Sem histórico (camiseta só tem pedido cancelado), cai nos relacionados da categoria.
        mvc.perform(get(BASE + "/produtos/" + camiseta + "/quem-comprou-tambem"))
                .andExpect(jsonPath("$[0].nome", is("Calça Jeans")));
        mvc.perform(get(BASE + "/produtos/mais-vendidos?limite=2"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].nome", is("Calça Jeans")))
                .andExpect(jsonPath("$[1].nome", is("Fone Café Bluetooth")));
        mvc.perform(get(BASE + "/produtos/mais-vendidos?categoriaId=" + eletro))
                .andExpect(jsonPath("$[0].nome", is("Fone Café Bluetooth")));
        mvc.perform(get(BASE + "/produtos/999999/relacionados")).andExpect(status().isNotFound());
    }

    @Test
    void avaliacoesPublicasComResumoFiltroEOrdem() throws Exception {
        mvc.perform(get(BASE + "/produtos/" + smartphone + "/avaliacoes/resumo"))
                .andExpect(jsonPath("$.notaMedia", is(4.5)))
                .andExpect(jsonPath("$.total", is(2)))
                .andExpect(jsonPath("$.distribuicao.5", is(1)))
                .andExpect(jsonPath("$.distribuicao.4", is(1)))
                .andExpect(jsonPath("$.distribuicao.1", is(0)));
        mvc.perform(get(BASE + "/produtos/" + camiseta + "/avaliacoes/resumo"))
                .andExpect(jsonPath("$.notaMedia", nullValue()))
                .andExpect(jsonPath("$.total", is(0)));
        mvc.perform(get(BASE + "/produtos/" + smartphone + "/avaliacoes?ordem=PIORES"))
                .andExpect(jsonPath("$.totalRegistros", is(2)))
                .andExpect(jsonPath("$.conteudo[0].nota", is(4)))
                .andExpect(jsonPath("$.conteudo[0].autor", is("Beto")));
        mvc.perform(get(BASE + "/produtos/" + smartphone + "/avaliacoes?nota=5"))
                .andExpect(jsonPath("$.totalRegistros", is(1)))
                .andExpect(jsonPath("$.conteudo[0].autor", is("Ana")));
        // Oculta não aparece nem conta.
        jdbc.update("UPDATE avaliacao_produto SET oculta = 1 WHERE nota = 5");
        mvc.perform(get(BASE + "/produtos/" + smartphone + "/avaliacoes/resumo"))
                .andExpect(jsonPath("$.total", is(1))).andExpect(jsonPath("$.notaMedia", is(4.0)));
    }

    @Test
    void cotacaoDeFreteSemCarrinho() throws Exception {
        // Calça R$ 200, 0,300 kg (peso padrão), CEP da região 0: 15+1,2 / 20+1,5 / 25+1,8.
        mvc.perform(post(BASE + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"01310-100\",\"itens\":[{\"varianteId\":" + calcaVar + ",\"quantidade\":1}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal", is(200.0)))
                .andExpect(jsonPath("$.freteGratisAcima", is(500.0)))
                .andExpect(jsonPath("$.faltaParaFreteGratis", is(300.0)))
                .andExpect(jsonPath("$.opcoes[*].servico", contains("RETIRADA_NA_LOJA", "ECONOMICO", "PADRAO", "EXPRESSO")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(16.2)))
                .andExpect(jsonPath("$.opcoes[1].prazoDias", is(8)))
                .andExpect(jsonPath("$.opcoes[2].valor", is(21.5)))
                .andExpect(jsonPath("$.opcoes[3].valor", is(26.8)))
                .andExpect(jsonPath("$.opcoes[3].prazoDias", is(3)))
                .andExpect(jsonPath("$.opcoes[3].gratis", is(false)));
        // Acima do limite (smartphone com promoção, R$ 800): tudo grátis, mantendo o valor original.
        mvc.perform(post(BASE + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"69900000\",\"itens\":[{\"varianteId\":" + smartPreto + ",\"quantidade\":1}]}"))
                .andExpect(jsonPath("$.faltaParaFreteGratis", is(0)))
                .andExpect(jsonPath("$.opcoes[1].valor", is(0.0)))
                .andExpect(jsonPath("$.opcoes[1].valorOriginal", is(19.44)))
                .andExpect(jsonPath("$.opcoes[1].gratis", is(true)))
                .andExpect(jsonPath("$.opcoes[1].prazoDias", is(10)));
        mvc.perform(post(BASE + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"123\",\"itens\":[{\"varianteId\":" + calcaVar + ",\"quantidade\":1}]}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(BASE + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"01310100\",\"itens\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"01310100\",\"itens\":[{\"varianteId\":999999,\"quantidade\":1}]}"))
                .andExpect(status().isNotFound());
        // Variante de outra loja não cota.
        mvc.perform(post("/api/v1/vitrine/outra/frete/cotacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cep\":\"01310100\",\"itens\":[{\"varianteId\":" + calcaVar + ",\"quantidade\":1}]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void buscaComCatalogoGrandeNaoTrava() throws Exception {
        for (int i = 0; i < 600; i++) {
            long p = produto(loja, moda, "Cabo Teste " + i, "Marca" + (i % 7));
            variante(p, "BULK-" + i, "19.90", null, "3");
        }
        for (String url : new String[] {"/produtos?busca=cabo&size=16", "/facetas?busca=cabo", "/busca/sugestoes?q=cabo",
                "/produtos?busca=cabo&ordem=MAIS_VENDIDOS", "/produtos?categoriaId=" + eletro + "&ordem=MELHOR_AVALIADOS"}) {
            long inicio = System.nanoTime();
            mvc.perform(get(BASE + url)).andExpect(status().isOk());
            long ms = (System.nanoTime() - inicio) / 1_000_000;
            org.junit.jupiter.api.Assertions.assertTrue(ms < 5000, url + " levou " + ms + " ms");
        }
    }

    // ---- utilitários ----

    private void nomes(String caminho, String... esperados) throws Exception {
        var r = mvc.perform(get(BASE + caminho)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRegistros", is(esperados.length)));
        if (esperados.length > 0) {
            r.andExpect(jsonPath("$.conteudo[*].nome", contains(esperados)));
        }
    }

    private void ordem(String ordem, String... esperados) throws Exception {
        mvc.perform(get(BASE + "/produtos?ordem=" + ordem)).andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[*].nome", contains(esperados)));
    }

    private long insere(String sql) {
        jdbc.update(sql);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long categoria(long lojaId, String nome, Long pai) {
        return insere("INSERT INTO categoria_loja (loja_id, categoria_pai_id, nome, ordem, situacao, data_criacao, data_atualizacao) VALUES ("
                + lojaId + ", " + pai + ", '" + nome + "', 0, 'A', NOW(6), NOW(6))");
    }

    private long produto(long lojaId, long categoriaId, String nome, String marca) {
        return insere("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, marca, situacao, data_criacao, data_atualizacao) VALUES ("
                + lojaId + ", " + categoriaId + ", '" + nome + "', '" + marca + "', 'A', NOW(6), NOW(6))");
    }

    private long variante(long produtoId, String sku, String preco, String promocional, String estoque) {
        return insere("INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, preco_promocional, estoque_quantidade, ncm, "
                + "situacao, data_criacao, data_atualizacao) VALUES (" + produtoId + ", '" + sku + "', " + preco + ", " + promocional
                + ", " + estoque + ", '61091000', 'A', NOW(6), NOW(6))");
    }

    private void avaliacao(long produtoId, long clienteId, int nota, String comentario) {
        insere("INSERT INTO avaliacao_produto (loja_id, produto_loja_id, cliente_loja_id, pedido_id, nota, comentario, data_criacao, "
                + "data_atualizacao) VALUES (" + loja + ", " + produtoId + ", " + clienteId + ", 1, " + nota + ", '" + comentario
                + "', NOW(6), NOW(6))");
    }

    private long pedido(long lojaId, long clienteId, String situacao) {
        return insere("INSERT INTO pedido (loja_id, cliente_loja_id, carrinho_id, forma_pagamento, valor_subtotal, valor_total, situacao, "
                + "data_criacao, data_atualizacao) VALUES (" + lojaId + ", " + clienteId + ", NULL, 'PIX', 10, 10, '" + situacao
                + "', NOW(6), NOW(6))");
    }

    private void item(long pedidoId, long varianteId, int quantidade) {
        insere("INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade, preco_unitario, "
                + "valor_total, data_criacao, data_atualizacao) VALUES (" + pedidoId + ", " + varianteId + ", 'S', 'N', " + quantidade
                + ", 10, 10, NOW(6), NOW(6))");
    }
}
