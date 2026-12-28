package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.service.CarrinhoExpiracaoService;
import br.com.cactusdigital.erp.loja.service.LembreteCarrinhoService;
import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** Lembrete de carrinho abandonado: um aviso por carrinho, só com e-mail informado, com MySQL real. */
@Testcontainers
@SpringBootTest
class LembreteCarrinhoIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.loja.notificacao.dispatch-delay-ms", () -> "3600000");
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @Autowired CarrinhoExpiracaoService expiracao;
    @Autowired LembreteCarrinhoService lembrete;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Lb', ?, NOW(6), NOW(6))", "lb" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'Camiseta', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 10, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private String carrinhoComItem() throws Exception {
        String json = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(json);
        assertThat(m.find()).isTrue();
        String token = m.group(1);
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":2}")).andExpect(status().isCreated());
        return token;
    }

    private void expirar(String token) {
        // Simula inatividade: recua a última atividade além do TTL e roda o job de expiração.
        jdbc.update("UPDATE carrinho SET data_atualizacao = DATE_SUB(NOW(6), INTERVAL 2 HOUR) WHERE token = ?", token);
        expiracao.expirarCarrinhosInativos();
        // O job atualiza data_atualizacao ao marcar ABANDONADO; o lembrete olha só abandonos recentes.
    }

    private int avisos(String token) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM notificacao_loja n JOIN carrinho c ON c.id = n.carrinho_id
                WHERE c.token = ? AND n.evento = 'CARRINHO_ABANDONADO'
                """, Integer.class, token);
    }

    @Test
    void carrinhoAbandonadoComEmailGeraUmUnicoLembrete() throws Exception {
        String token = carrinhoComItem();
        mvc.perform(put("/api/v1/carrinhos/" + token + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Ana@X.com\"}")).andExpect(status().isNoContent());
        expirar(token);

        lembrete.registrarLembretes();
        lembrete.registrarLembretes();

        assertThat(avisos(token)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT n.destinatario FROM notificacao_loja n JOIN carrinho c ON c.id = n.carrinho_id WHERE c.token = ?",
                String.class, token)).isEqualTo("ana@x.com");
        assertThat(jdbc.queryForObject("SELECT n.corpo FROM notificacao_loja n JOIN carrinho c ON c.id = n.carrinho_id WHERE c.token = ?",
                String.class, token)).contains("Camiseta");
    }

    @Test
    void semEmailOuAindaAbertoNaoGeraLembrete() throws Exception {
        String semEmail = carrinhoComItem();
        expirar(semEmail);
        String aberto = carrinhoComItem();
        mvc.perform(put("/api/v1/carrinhos/" + aberto + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"b@x.com\"}")).andExpect(status().isNoContent());

        lembrete.registrarLembretes();

        assertThat(avisos(semEmail)).isZero();
        assertThat(avisos(aberto)).isZero();
    }

    private void informar(String token, String email) throws Exception {
        mvc.perform(put("/api/v1/carrinhos/" + token + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isNoContent());
    }

    private String tokenDoLembrete(String token) {
        return jdbc.queryForObject("SELECT lembrete_token FROM carrinho WHERE token = ?", String.class, token);
    }

    private org.springframework.test.web.servlet.ResultActions link(String acao, String lembreteToken) throws Exception {
        return mvc.perform(post("/api/v1/carrinhos/lembretes/" + acao).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + lembreteToken + "\"}"));
    }

    private BigDecimal reservado() {
        return jdbc.queryForObject("SELECT estoque_reservado FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId);
    }

    @Test
    void emailSemConsentimentoNaoRecebeLembrete() throws Exception {
        String token = carrinhoComItem();
        jdbc.update("UPDATE carrinho SET email = 'c@x.com' WHERE token = ?", token);
        expirar(token);
        lembrete.registrarLembretes();
        assertThat(avisos(token)).isZero();
    }

    @Test
    void limitaUmLembretePorDiaPorEmail() throws Exception {
        String primeiro = carrinhoComItem();
        informar(primeiro, "d@x.com");
        String segundo = carrinhoComItem();
        informar(segundo, "d@x.com");
        expirar(primeiro);
        expirar(segundo);
        lembrete.registrarLembretes();
        lembrete.registrarLembretes();
        assertThat(avisos(primeiro) + avisos(segundo)).isEqualTo(1);
    }

    @Test
    void linkDoEmailRecuperaOCarrinhoEReservaDeNovoUmaVez() throws Exception {
        String token = carrinhoComItem();
        informar(token, "e@x.com");
        expirar(token);
        lembrete.registrarLembretes();
        assertThat(reservado()).isEqualByComparingTo("0");
        String lembreteToken = tokenDoLembrete(token);
        assertThat(jdbc.queryForObject("SELECT n.corpo FROM notificacao_loja n JOIN carrinho c ON c.id = n.carrinho_id WHERE c.token = ?",
                String.class, token)).contains("/carrinho/recuperar?t=" + lembreteToken, "/descadastrar?t=" + lembreteToken);

        link("recuperar", lembreteToken).andExpect(status().isOk());
        link("recuperar", lembreteToken).andExpect(status().isOk());

        assertThat(reservado()).isEqualByComparingTo("2");
        link("recuperar", "inexistente").andExpect(status().isNotFound());
    }

    @Test
    void recuperarTiraOItemSemEstoque() throws Exception {
        String token = carrinhoComItem();
        informar(token, "f@x.com");
        expirar(token);
        jdbc.update("UPDATE variante_produto_loja SET estoque_quantidade = 1 WHERE id = ?", varianteId);
        link("recuperar", tokenDoLembrete(token)).andExpect(status().isOk());
        assertThat(reservado()).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM item_carrinho i JOIN carrinho c ON c.id = i.carrinho_id WHERE c.token = ?",
                Integer.class, token)).isZero();
    }

    @Test
    void descadastroCancelaOPendenteEImpedeNovosEnvios() throws Exception {
        String token = carrinhoComItem();
        informar(token, "g@x.com");
        expirar(token);
        lembrete.registrarLembretes();
        link("descadastro", tokenDoLembrete(token)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT n.situacao FROM notificacao_loja n JOIN carrinho c ON c.id = n.carrinho_id WHERE c.token = ?",
                String.class, token)).isEqualTo("FALHA");

        jdbc.update("UPDATE notificacao_loja SET data_criacao = DATE_SUB(NOW(6), INTERVAL 30 DAY) WHERE destinatario = 'g@x.com'");
        String outro = carrinhoComItem();
        informar(outro, "g@x.com");
        expirar(outro);
        lembrete.registrarLembretes();
        assertThat(avisos(outro)).isZero();
    }

    @Test
    void emailInvalidoEhRejeitado() throws Exception {
        String token = carrinhoComItem();
        mvc.perform(put("/api/v1/carrinhos/" + token + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nao-e-email\"}")).andExpect(status().isBadRequest());
    }
}
