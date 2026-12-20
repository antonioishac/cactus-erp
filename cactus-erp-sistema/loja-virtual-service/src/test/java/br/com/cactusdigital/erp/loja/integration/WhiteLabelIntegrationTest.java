package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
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

/** Tema, imagens de marca, blocos de confiança e o endpoint público único /tema, com MySQL e disco reais. */
@Testcontainers
@SpringBootTest
class WhiteLabelIntegrationTest {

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
        sub = "wl" + System.nanoTime();
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Boutique', ?, NOW(6), NOW(6))", sub);
        loja = ultimo();
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Outra', ?, NOW(6), NOW(6))", sub + "x");
        outraLoja = ultimo();
    }

    private long ultimo() {
        return jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
    }

    private RequestPostProcessor lojista(long lojaId) {
        return jwt().jwt(j -> j.claim("lojaId", lojaId)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    private void salvarTema(String json, int esperado) throws Exception {
        mvc.perform(put("/api/v1/lojas/{id}/tema", loja).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(esperado));
    }

    @Test
    void semConfiguracaoDevolvePadraoEPublicoSemToken() throws Exception {
        mvc.perform(get("/api/v1/vitrine/{s}/tema", sub))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loja.subdominio").value(sub))
                .andExpect(jsonPath("$.estilo.fonte").value("Inter"))
                .andExpect(jsonPath("$.estilo.colunasGrade").value(4))
                .andExpect(jsonPath("$.estilo.modoTema").value("CLARO"))
                .andExpect(jsonPath("$.localizacao.moeda").value("BRL"))
                .andExpect(jsonPath("$.homeSecoes.length()").value(7))
                .andExpect(jsonPath("$.homeSecoes[0].secao").value("BANNERS"))
                .andExpect(jsonPath("$.faviconUrl").doesNotExist());
        mvc.perform(get("/api/v1/vitrine/inexistente-xyz/tema")).andExpect(status().isNotFound());
    }

    @Test
    void temaCompletoGravadoAparecePublicoComMenusPaginasSeoEBlocos() throws Exception {
        salvarTema("""
                {"corPrimaria":"#112233","corSecundaria":"#223344","corDestaque":"#ff0000","corFundo":"#fafafa","corTexto":"#111111",
                 "corFundoEscuro":"#0a0a0a","corTextoEscuro":"#eeeeee","fonte":"Poppins","raioBorda":16,"estiloBotao":"PILULA",
                 "estiloCard":"BORDA","densidade":"COMPACTA","modoTema":"AUTOMATICO","colunasGrade":3,
                 "homeSecoes":[{"secao":"PROMOCOES","ativa":true},{"secao":"BANNERS","ativa":true},{"secao":"MARCAS","ativa":false}],
                 "cssCustomizado":".x{color:red} /* ok */","moeda":"USD","idioma":"en-US","textoParcelamento":"até 6x sem juros",
                 "avisoTopo":"Frete grátis acima de R$ 199","avisoLink":"/produtos"}
                """, 200);
        jdbc.update("INSERT INTO loja_configuracao (loja_id, seo_titulo, seo_descricao, dominio_proprio, google_analytics_id, meta_pixel_id, "
                + "data_criacao, data_atualizacao) VALUES (?, 'Boutique Maria', 'Moda feminina', ?, 'G-ABC1234', '12345678', NOW(6), NOW(6))",
                loja, "www." + sub + ".com.br");
        jdbc.update("INSERT INTO loja_pagina (loja_id, slug, titulo, conteudo, situacao, data_criacao, data_atualizacao) "
                + "VALUES (?, 'trocas', 'Trocas', 'texto', 'A', NOW(6), NOW(6))", loja);
        jdbc.update("INSERT INTO loja_pagina (loja_id, slug, titulo, conteudo, situacao, data_criacao, data_atualizacao) "
                + "VALUES (?, 'rascunho', 'Rascunho', 'texto', 'I', NOW(6), NOW(6))", loja);
        jdbc.update("INSERT INTO loja_menu_item (loja_id, posicao, rotulo, url, ordem, situacao, data_criacao, data_atualizacao) "
                + "VALUES (?, 'CABECALHO', 'Novidades', '/produtos', 0, 'A', NOW(6), NOW(6))", loja);
        jdbc.update("INSERT INTO loja_menu_item (loja_id, posicao, rotulo, url, ordem, situacao, data_criacao, data_atualizacao) "
                + "VALUES (?, 'RODAPE', 'Trocas', '/pagina/trocas', 0, 'A', NOW(6), NOW(6))", loja);
        mvc.perform(put("/api/v1/lojas/{id}/blocos-confianca", loja).with(lojista(loja)).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"icone\":\"shield\",\"titulo\":\"Compra segura\",\"descricao\":\"Seus dados protegidos\"},{\"titulo\":\"Troca em 7 dias\"}]"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/vitrine/{s}/tema", sub))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cores.primaria").value("#112233"))
                .andExpect(jsonPath("$.cores.destaque").value("#ff0000"))
                .andExpect(jsonPath("$.cores.fundoEscuro").value("#0a0a0a"))
                .andExpect(jsonPath("$.estilo.fonte").value("Poppins"))
                .andExpect(jsonPath("$.estilo.fonteUrl").value("https://fonts.googleapis.com/css2?family=Poppins:wght@400;500;600;700&display=swap"))
                .andExpect(jsonPath("$.estilo.raioBorda").value(16))
                .andExpect(jsonPath("$.estilo.estiloBotao").value("PILULA"))
                .andExpect(jsonPath("$.estilo.modoTema").value("AUTOMATICO"))
                .andExpect(jsonPath("$.estilo.colunasGrade").value(3))
                .andExpect(jsonPath("$.homeSecoes[0].secao").value("PROMOCOES"))
                .andExpect(jsonPath("$.homeSecoes[1].secao").value("BANNERS"))
                .andExpect(jsonPath("$.homeSecoes[2].secao").value("MARCAS"))
                .andExpect(jsonPath("$.homeSecoes[2].ativa").value(false))
                .andExpect(jsonPath("$.homeSecoes[6].ativa").value(false))
                .andExpect(jsonPath("$.cssCustomizado").value(".x{color:red}"))
                .andExpect(jsonPath("$.localizacao.moeda").value("USD"))
                .andExpect(jsonPath("$.localizacao.idioma").value("en-US"))
                .andExpect(jsonPath("$.textos.avisoTopo").value("Frete grátis acima de R$ 199"))
                .andExpect(jsonPath("$.textos.textoParcelamento").value("até 6x sem juros"))
                .andExpect(jsonPath("$.seo.titulo").value("Boutique Maria"))
                .andExpect(jsonPath("$.seo.googleAnalyticsId").value("G-ABC1234"))
                .andExpect(jsonPath("$.seo.metaPixelId").value("12345678"))
                .andExpect(jsonPath("$.dominioProprio").value("www." + sub + ".com.br"))
                .andExpect(jsonPath("$.menuCabecalho[0].rotulo").value("Novidades"))
                .andExpect(jsonPath("$.menuRodape[0].link").value("/pagina/trocas"))
                .andExpect(jsonPath("$.paginas.length()").value(1))
                .andExpect(jsonPath("$.paginas[0].slug").value("trocas"))
                .andExpect(jsonPath("$.blocosConfianca.length()").value(2))
                .andExpect(jsonPath("$.blocosConfianca[0].icone").value("shield"))
                .andExpect(jsonPath("$.blocosConfianca[1].icone").value("check"));

        // o domínio próprio resolve o tenant
        mvc.perform(get("/api/v1/vitrine/dominio/{h}", "www." + sub + ".com.br"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subdominio").value(sub));
        mvc.perform(get("/api/v1/vitrine/dominio/{h}", "naoexiste.com.br")).andExpect(status().isNotFound());
    }

    @Test
    void validacoesRecusamFonteCssPerigosoSecaoRepetidaEMoeda() throws Exception {
        salvarTema("{\"fonte\":\"Comic Papyrus\"}", 422);
        salvarTema("{\"cssCustomizado\":\"@import url(https://x.com/a.css);\"}", 422);
        salvarTema("{\"cssCustomizado\":\"a{background:url(http://x.com/a.png)}\"}", 422);
        salvarTema("{\"cssCustomizado\":\"a{width:expression(alert(1))}\"}", 422);
        salvarTema("{\"cssCustomizado\":\"</style><script>x</script>\"}", 422);
        salvarTema("{\"homeSecoes\":[{\"secao\":\"BANNERS\",\"ativa\":true},{\"secao\":\"BANNERS\",\"ativa\":false}]}", 422);
        salvarTema("{\"moeda\":\"XXX\"}", 422);
        salvarTema("{\"corPrimaria\":\"vermelho\"}", 400);
        salvarTema("{\"colunasGrade\":9}", 400);
        salvarTema("{\"cssCustomizado\":\"a{background:url(https://cdn.x.com/a.png)}\"}", 200);
    }

    @Test
    void imagensDeMarcaSobemFicamPublicasENaoVazamEntreLojas() throws Exception {
        for (String tipo : new String[] {"logo-escuro", "favicon", "imagem-social"}) {
            mvc.perform(multipart(HttpMethod.PUT, "/api/v1/lojas/{id}/marca/{t}", loja, tipo)
                    .file(new MockMultipartFile("arquivo", "x.bin", "text/plain", PNG)).with(lojista(loja)))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/v1/vitrine/{s}/marca/{t}", sub, tipo)).andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"));
        }
        mvc.perform(get("/api/v1/vitrine/{s}/tema", sub))
                .andExpect(jsonPath("$.marca.logoEscuroUrl").value(org.hamcrest.Matchers.startsWith("/api/v1/vitrine/" + sub + "/marca/logo-escuro?v=")))
                .andExpect(jsonPath("$.faviconUrl").exists()).andExpect(jsonPath("$.logoEscuroUrl").exists())
                .andExpect(jsonPath("$.marca.imagemSocialUrl").exists());
        // texto disfarçado de imagem é recusado; tipo desconhecido é 404
        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/lojas/{id}/marca/favicon", loja)
                .file(new MockMultipartFile("arquivo", "x.png", "image/png", "nao sou imagem".getBytes())).with(lojista(loja)))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/v1/vitrine/{s}/marca/outro", sub)).andExpect(status().isNotFound());
        // outra loja não mexe nem lê
        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/lojas/{id}/marca/favicon", loja)
                .file(new MockMultipartFile("arquivo", "x.png", "image/png", PNG)).with(lojista(outraLoja)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/lojas/{id}/tema", loja).with(lojista(outraLoja)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        // remover
        mvc.perform(delete("/api/v1/lojas/{id}/marca/favicon", loja).with(lojista(loja))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/vitrine/{s}/marca/favicon", sub)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT favicon_chave FROM loja_tema WHERE loja_id = ?", String.class, loja)).isNull();
    }
}
