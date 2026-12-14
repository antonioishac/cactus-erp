package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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

/** Upload, leitura pública e exclusão de imagens, com disco e MySQL reais. */
@Testcontainers
@SpringBootTest
class ImagemProdutoIntegrationTest {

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
    }

    private static final byte[] PNG = imagem("png");
    private static final byte[] JPG = imagem("jpg");

    private static byte[] imagem(String formato) {
        var saida = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB), formato, saida);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return saida.toByteArray();
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;
    long loja;
    long produto;
    String sub;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        sub = "img" + System.nanoTime();
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Img', ?, NOW(6), NOW(6))", sub);
        loja = ultimo("loja");
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", loja);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                loja, ultimo("categoria_loja"));
        produto = ultimo("produto_loja");
    }

    private long ultimo(String tabela) {
        return jdbc.queryForObject("SELECT MAX(id) FROM " + tabela, Long.class);
    }

    private RequestPostProcessor lojista(long lojaId) {
        return jwt().jwt(j -> j.claim("lojaId", lojaId)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    private long enviar(byte[] bytes) throws Exception {
        mvc.perform(multipart("/api/v1/produtos-loja/{p}/imagens", produto)
                        .file(new MockMultipartFile("arquivo", "a.bin", "text/plain", bytes)).with(lojista(loja)))
                .andExpect(status().isCreated());
        return ultimo("produto_loja_imagem");
    }

    private long arquivos() throws IOException {
        try (var lista = Files.list(pasta)) {
            return lista.count();
        }
    }

    @Test
    void envioApareceNaVitrineENaOrdemEscolhida() throws Exception {
        long png = enviar(PNG);
        long jpg = enviar(JPG);
        mvc.perform(put("/api/v1/produtos-loja/{p}/imagens/{i}/principal", produto, jpg).with(lojista(loja)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}", sub, produto))
                .andExpect(jsonPath("$.imagens", contains((int) jpg, (int) png)));
        mvc.perform(get("/api/v1/vitrine/{s}/imagens/{i}", sub, png))
                .andExpect(status().isOk())
                // o tipo vem do conteúdo, não do "text/plain" declarado no envio
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", containsString("public")));
    }

    @Test
    void logoApareceNaVitrineETrocaApagaOAnterior() throws Exception {
        long antes = arquivos();
        for (byte[] bytes : new byte[][] {PNG, JPG}) {
            mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/v1/lojas/{l}/logo", loja)
                            .file(new MockMultipartFile("arquivo", bytes)).with(lojista(loja)))
                    .andExpect(status().isNoContent());
        }
        assertThat(arquivos()).isEqualTo(antes + 1);
        mvc.perform(get("/api/v1/vitrine/{s}/logo", sub)).andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/api/v1/vitrine/{s}", sub)).andExpect(jsonPath("$.logo", containsString("logo-")));
        mvc.perform(delete("/api/v1/lojas/{l}/logo", loja).with(lojista(loja + 1000))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/lojas/{l}/logo", loja).with(lojista(loja))).andExpect(status().isNoContent());
        assertThat(arquivos()).isEqualTo(antes);
        mvc.perform(get("/api/v1/vitrine/{s}/logo", sub)).andExpect(status().isNotFound());
    }

    @Test
    void recusaArquivoQueNaoEhImagem() throws Exception {
        long antes = arquivos();
        mvc.perform(multipart("/api/v1/produtos-loja/{p}/imagens", produto)
                        .file(new MockMultipartFile("arquivo", "a.png", "image/png", "<svg/>".getBytes())).with(lojista(loja)))
                .andExpect(status().isUnprocessableContent());
        assertThat(arquivos()).isEqualTo(antes);
    }

    @Test
    void outraLojaNaoEnviaNemLeEProdutoInativoNaoExpoe() throws Exception {
        long imagem = enviar(PNG);
        mvc.perform(multipart("/api/v1/produtos-loja/{p}/imagens", produto)
                        .file(new MockMultipartFile("arquivo", PNG)).with(lojista(loja + 1000)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/produtos-loja/{p}/imagens/{i}", produto, imagem).with(lojista(loja + 1000)))
                .andExpect(status().isForbidden());
        jdbc.update("UPDATE produto_loja SET situacao = 'I' WHERE id = ?", produto);
        mvc.perform(get("/api/v1/vitrine/{s}/imagens/{i}", sub, imagem)).andExpect(status().isNotFound());
    }

    @Test
    void excluirImagemOuProdutoApagaOsArquivos() throws Exception {
        long antes = arquivos();
        long imagem = enviar(PNG);
        enviar(JPG);
        mvc.perform(delete("/api/v1/produtos-loja/{p}/imagens/{i}", produto, imagem).with(lojista(loja)))
                .andExpect(status().isNoContent());
        assertThat(arquivos()).isEqualTo(antes + 1);
        mvc.perform(delete("/api/v1/produtos-loja/{p}", produto).with(lojista(loja))).andExpect(status().isNoContent());
        assertThat(arquivos()).isEqualTo(antes);
    }
}
