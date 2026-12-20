package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Banners, marca, edição em lote, kanban e pendências do painel do lojista, com MySQL e disco reais. */
@Testcontainers
@SpringBootTest
class PainelLojistaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @TempDir
    static Path pasta;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.loja.imagens.base-path", () -> pasta.toString());
        registry.add("cactus.loja.notificacao.dispatch-delay-ms", () -> "3600000");
    }

    private static final byte[] PNG = png();

    private static byte[] png() {
        var saida = new ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", saida);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return saida.toByteArray();
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;
    long loja;
    long outraLoja;
    String sub;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sub = "pn" + System.nanoTime();
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Painel', ?, NOW(6), NOW(6))", sub);
        loja = ultimo("loja");
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Outra', ?, NOW(6), NOW(6))", sub + "x");
        outraLoja = ultimo("loja");
    }

    private long ultimo(String tabela) {
        return jdbc.queryForObject("SELECT MAX(id) FROM " + tabela, Long.class);
    }

    private RequestPostProcessor lojista(long lojaId) {
        return jwt().jwt(j -> j.claim("lojaId", lojaId)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    private long criarBanner(String titulo, String extras) throws Exception {
        mvc.perform(post("/api/v1/banners").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + loja + ",\"titulo\":\"" + titulo + "\"" + extras + "}")).andExpect(status().isCreated());
        return ultimo("banner_loja");
    }

    @Test
    void bannerVigenteAparecePublicoComImagemEOutrosFicamDeFora() throws Exception {
        long a = criarBanner("Black Friday", ",\"link\":\"/categoria/ofertas\",\"textoBotao\":\"Ver ofertas\"");
        long b = criarBanner("Futuro", ",\"inicioEm\":\"2999-01-01\"");
        long c = criarBanner("Vencido", ",\"fimEm\":\"2020-01-01\"");
        long d = criarBanner("Inativo", "");
        mvc.perform(patch("/api/v1/banners/{id}/situacao", d).param("situacao", "INATIVO").with(lojista(loja))).andExpect(status().isOk());
        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/banners/{id}/imagem", a)
                .file(new MockMultipartFile("arquivo", "x.bin", "text/plain", PNG)).with(lojista(loja)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.temImagem").value(true));

        mvc.perform(get("/api/v1/vitrine/{s}/banners", sub))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].titulo").value("Black Friday"))
                .andExpect(jsonPath("$[0].textoBotao").value("Ver ofertas"))
                .andExpect(jsonPath("$[0].temImagem").value(true));
        mvc.perform(get("/api/v1/vitrine/{s}/banners/{id}/imagem", sub, a)).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/png"));
        // banner fora da vigência não vaza pela vitrine
        mvc.perform(get("/api/v1/vitrine/{s}/banners/{id}/imagem", sub, b)).andExpect(status().isNotFound());
        assertThat(c).isPositive();
    }

    @Test
    void periodoInvertidoEOutraLojaSaoRecusados() throws Exception {
        mvc.perform(post("/api/v1/banners").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + loja + ",\"titulo\":\"X\",\"inicioEm\":\"2030-02-01\",\"fimEm\":\"2030-01-01\"}"))
                .andExpect(status().isUnprocessableEntity());
        long id = criarBanner("Meu", "");
        mvc.perform(patch("/api/v1/banners/{id}/situacao", id).param("situacao", "INATIVO").with(lojista(outraLoja)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/banners").param("lojaId", String.valueOf(loja)).with(lojista(outraLoja)))
                .andExpect(status().isForbidden());
    }

    @Test
    void reordenarExigeExatamenteOsBannersDaPosicao() throws Exception {
        long a = criarBanner("A", "");
        long b = criarBanner("B", "");
        long f = criarBanner("Faixa", ",\"posicao\":\"FAIXA\"");
        mvc.perform(put("/api/v1/banners/ordem").param("lojaId", String.valueOf(loja)).param("posicao", "HERO").with(lojista(loja))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + b + "," + a + "]}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/vitrine/{s}/banners", sub))
                .andExpect(jsonPath("$[0].titulo").value("B")).andExpect(jsonPath("$[1].titulo").value("A"))
                .andExpect(jsonPath("$[2].titulo").value("Faixa"));
        mvc.perform(put("/api/v1/banners/ordem").param("lojaId", String.valueOf(loja)).param("posicao", "HERO").with(lojista(loja))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + a + "," + f + "]}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void marcaSalvaEPublicaECorInvalidaERecusada() throws Exception {
        mvc.perform(put("/api/v1/lojas/{l}/personalizacao", loja).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"corPrimaria\":\"#0a7d4b\",\"corDestaque\":\"#ff6a00\",\"slogan\":\"Do campo à mesa\",\"textoAnuncio\":\"Frete grátis\",\"whatsapp\":\"11999990000\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/vitrine/{s}/personalizacao", sub))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corPrimaria").value("#0a7d4b"))
                .andExpect(jsonPath("$.corDestaque").value("#ff6a00"))
                .andExpect(jsonPath("$.slogan").value("Do campo à mesa"));
        // segunda gravação limpa o que veio vazio
        mvc.perform(put("/api/v1/lojas/{l}/personalizacao", loja).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"slogan\":\"\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/lojas/{l}/personalizacao", loja).with(lojista(loja)))
                .andExpect(jsonPath("$.slogan").doesNotExist()).andExpect(jsonPath("$.corPrimaria").doesNotExist());
        mvc.perform(put("/api/v1/lojas/{l}/personalizacao", loja).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"corPrimaria\":\"verde\"}")).andExpect(status().isBadRequest());
    }

    private long produto(String nome, long categoria, String preco, int estoque) {
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, ?, NOW(6), NOW(6))",
                loja, categoria, nome);
        long id = ultimo("produto_loja");
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, preco_promocional, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, NULL, ?, '61091000', NOW(6), NOW(6))
                """, id, "SK" + System.nanoTime(), new BigDecimal(preco), estoque);
        return id;
    }

    private long categoria(String nome, long lojaId) {
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, NOW(6), NOW(6))", lojaId, nome);
        return ultimo("categoria_loja");
    }

    @Test
    void loteReajustaPrecoInativaETrocaCategoriaTudoOuNada() throws Exception {
        long cat = categoria("C1", loja);
        long cat2 = categoria("C2", loja);
        long p1 = produto("P1", cat, "100.00", 10);
        long p2 = produto("P2", cat, "40.00", 10);

        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p1 + "," + p2 + "],\"ajustePercentualPreco\":10,\"categoriaLojaId\":" + cat2 + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.produtosAtualizados").value(2))
                .andExpect(jsonPath("$.variantesComPrecoAjustado").value(2));
        assertThat(jdbc.queryForObject("SELECT preco_venda FROM variante_produto_loja WHERE produto_loja_id = ?", BigDecimal.class, p1))
                .isEqualByComparingTo("110.00");
        assertThat(jdbc.queryForObject("SELECT categoria_loja_id FROM produto_loja WHERE id = ?", Long.class, p2)).isEqualTo(cat2);

        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p1 + "],\"situacao\":\"INATIVO\"}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT situacao FROM produto_loja WHERE id = ?", String.class, p1)).isEqualTo("I");

        // um id que não existe derruba o lote inteiro; ajuste absurdo e lote vazio também
        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p2 + ",99999999],\"ajustePercentualPreco\":50}")).andExpect(status().isUnprocessableEntity());
        assertThat(jdbc.queryForObject("SELECT preco_venda FROM variante_produto_loja WHERE produto_loja_id = ?", BigDecimal.class, p2))
                .isEqualByComparingTo("44.00");
        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p2 + "],\"ajustePercentualPreco\":900}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p2 + "]}")).andExpect(status().isUnprocessableEntity());
        // produto de outra loja é recusado
        mvc.perform(patch("/api/v1/produtos-loja/lote").with(lojista(outraLoja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoIds\":[" + p2 + "],\"situacao\":\"INATIVO\"}")).andExpect(status().isForbidden());
    }

    @Test
    void reordenarImagensDoProdutoTornaAPrimeiraAPrincipal() throws Exception {
        long p = produto("Foto", categoria("CI", loja), "10.00", 5);
        for (int i = 0; i < 3; i++) {
            mvc.perform(multipart("/api/v1/produtos-loja/{p}/imagens", p)
                    .file(new MockMultipartFile("arquivo", "a.bin", "text/plain", PNG)).with(lojista(loja))).andExpect(status().isCreated());
        }
        var ids = jdbc.queryForList("SELECT id FROM produto_loja_imagem WHERE produto_loja_id = ? ORDER BY ordem", Long.class, p);
        mvc.perform(put("/api/v1/produtos-loja/{p}/imagens/ordem", p).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[" + ids.get(2) + "," + ids.get(0) + "," + ids.get(1) + "]}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/produtos-loja/{p}/imagens", p).with(lojista(loja)))
                .andExpect(jsonPath("$[0].id").value(ids.get(2).intValue())).andExpect(jsonPath("$[2].id").value(ids.get(1).intValue()));
        mvc.perform(put("/api/v1/produtos-loja/{p}/imagens/ordem", p).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[" + ids.get(0) + "]}")).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void quadroEPainelContamPedidosEPendencias() throws Exception {
        long cat = categoria("CQ", loja);
        long semFoto = produto("SemFoto", cat, "10.00", 2);
        jdbc.update("INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (?, 'Ana', 'ana@x.com', NOW(6), NOW(6))", loja);
        long cliente = ultimo("cliente_loja");
        for (String situacao : new String[] {"AGUARDANDO_PAGAMENTO", "PAGO", "PAGO", "ENVIADO"}) {
            jdbc.update("""
                    INSERT INTO pedido (loja_id, cliente_loja_id, forma_pagamento, valor_subtotal, valor_total, situacao, data_pagamento, data_criacao, data_atualizacao)
                    VALUES (?, ?, 'PIX', 50.00, 50.00, ?, NOW(6), NOW(6), NOW(6))
                    """, loja, cliente, situacao);
        }
        mvc.perform(get("/api/v1/pedidos/quadro").param("lojaId", String.valueOf(loja)).with(lojista(loja)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.colunas[?(@.situacao=='PAGO')].total").value(2))
                .andExpect(jsonPath("$.colunas[?(@.situacao=='PAGO')].pedidos[0].clienteNome").value("Ana"))
                .andExpect(jsonPath("$.colunas[?(@.situacao=='ENTREGUE')].total").value(0));
        mvc.perform(get("/api/v1/lojas/{l}/painel", loja).with(lojista(loja)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aguardandoPagamento").value(1))
                .andExpect(jsonPath("$.aSeparar").value(2))
                .andExpect(jsonPath("$.aCaminho").value(1))
                .andExpect(jsonPath("$.variantesEstoqueBaixo").value(1))
                .andExpect(jsonPath("$.produtosSemImagem").value(1));
        assertThat(semFoto).isPositive();
        // lojista não enxerga o quadro de outra loja
        mvc.perform(get("/api/v1/pedidos/quadro").param("lojaId", String.valueOf(loja)).with(lojista(outraLoja)))
                .andExpect(status().isForbidden());
    }
}
