package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Administração da loja com MySQL real: configuração, frete próprio, retirada, páginas, equipe, estoque e formas de pagamento. */
@Testcontainers
@SpringBootTest
class AdminLojaIntegrationTest {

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
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Cp', ?, NOW(6), NOW(6))", "cp" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 100, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private static RequestPostProcessor lojista() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR"), new SimpleGrantedAuthority("LOJA_CONSULTAR"));
    }

    private String subdominio() {
        return jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId);
    }

    private String carrinho() throws Exception {
        String c = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(c);
        assertThat(m.find()).isTrue();
        String token = m.group(1);
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1}")).andExpect(status().isCreated());
        return token;
    }

    private void salvarConfig(String json) throws Exception {
        mvc.perform(put("/api/v1/lojas/" + lojaId + "/configuracao").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());
    }

    @Test
    void retiradaDesligadaSomeDasOpcoesERegraProprioCotaPorFaixaDeCep() throws Exception {
        String token = carrinho();
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310100"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.servico=='RETIRADA_NA_LOJA')]").isNotEmpty());

        mvc.perform(post("/api/v1/fretes-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"lojaId\":" + lojaId + ",\"nome\":\"Entrega SP\",\"cepInicio\":\"01000000\",\"cepFim\":\"05999999\","
                        + "\"valorBase\":10,\"valorPorKg\":2,\"prazoDias\":2}")).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/fretes-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"lojaId\":" + lojaId + ",\"nome\":\"Invertida\",\"cepInicio\":\"09000000\",\"cepFim\":\"01000000\","
                        + "\"valorBase\":1,\"prazoDias\":2}")).andExpect(status().isUnprocessableEntity());

        salvarConfig("{\"retiradaAtiva\":false}");
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310100")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.servico=='RETIRADA_NA_LOJA')]").isEmpty())
                .andExpect(jsonPath("$[?(@.nome=='Entrega SP')].prazoDias").value(2));
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "30140071")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nome=='Entrega SP')]").isEmpty());
        mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\",\"servicoFrete\":\"RETIRADA_NA_LOJA\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void formaDePagamentoDesligadaNaoCobraEAoMenosUmaPrecisaFicarLigada() throws Exception {
        String cfg = "{\"parcelasMax\":6,\"parcelasSemJuros\":3,\"jurosMensalPercent\":2,\"parcelaMinima\":5,\"pixExpiracaoMinutos\":30,"
                + "\"boletoVencimentoDias\":3,\"antifraudeValorAnalise\":1000,\"antifraudeValorRecusa\":5000,";
        mvc.perform(put("/api/v1/lojas/" + lojaId + "/config-pagamento").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content(cfg + "\"pixAtivo\":false,\"cartaoAtivo\":false,\"boletoAtivo\":false}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/lojas/" + lojaId + "/config-pagamento").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content(cfg + "\"pixAtivo\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.pixAtivo").value(false));

        String token = carrinho();
        mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/carrinhos/" + token + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"formaPagamento\":\"PIX\"}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/carrinhos/" + token + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"formaPagamento\":\"BOLETO\"}")).andExpect(status().is2xxSuccessful());
        mvc.perform(get("/api/v1/vitrine/" + subdominio() + "/institucional")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pixAtivo").value(false)).andExpect(jsonPath("$.boletoAtivo").value(true));
    }

    @Test
    void paginasSoApareceNaVitrineQuandoAtivasESlugNaoRepete() throws Exception {
        String corpo = "{\"lojaId\":" + lojaId + ",\"slug\":\"trocas\",\"titulo\":\"Trocas\",\"conteudo\":\"Em até 7 dias.\",\"situacao\":\"ATIVO\"}";
        mvc.perform(post("/api/v1/paginas-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/paginas-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/vitrine/" + subdominio() + "/paginas/trocas")).andExpect(status().isOk()).andExpect(jsonPath("$.titulo").value("Trocas"));
        long id = jdbc.queryForObject("SELECT id FROM loja_pagina WHERE loja_id = ?", Long.class, lojaId);
        mvc.perform(put("/api/v1/paginas-loja/" + id).with(lojista()).contentType(MediaType.APPLICATION_JSON).content(corpo.replace("ATIVO", "INATIVO")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/vitrine/" + subdominio() + "/paginas/trocas")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/paginas-loja/" + id).with(lojista())).andExpect(status().isNoContent());
    }

    @Test
    void dominioProprioEUnicoEntreLojasEEquipeNaoRepeteEmail() throws Exception {
        salvarConfig("{\"dominioProprio\":\"www.exemplo" + lojaId + ".com.br\",\"seoTitulo\":\"Minha loja\"}");
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Outra', ?, NOW(6), NOW(6))", "o" + System.nanoTime());
        long outra = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        mvc.perform(put("/api/v1/lojas/" + outra + "/configuracao").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dominioProprio\":\"www.exemplo" + lojaId + ".com.br\"}")).andExpect(status().isConflict());

        String u = "{\"lojaId\":" + lojaId + ",\"nome\":\"Ana\",\"email\":\"Ana@x.com\",\"papel\":\"GERENTE\"}";
        mvc.perform(post("/api/v1/usuarios-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(u)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ana@x.com"));
        mvc.perform(post("/api/v1/usuarios-loja").with(lojista()).contentType(MediaType.APPLICATION_JSON).content(u)).andExpect(status().isConflict());
    }

    @Test
    void estoqueListaOMenorPrimeiroEAjusteNaoPassaAbaixoDoReservado() throws Exception {
        mvc.perform(get("/api/v1/lojas/" + lojaId + "/estoque").with(lojista()).param("apenasBaixo", "true")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRegistros").value(0));
        mvc.perform(patch("/api/v1/variantes-produto-loja/" + varianteId + "/estoque").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantidade\":3}")).andExpect(status().isOk()).andExpect(jsonPath("$.disponivel").value(3));
        mvc.perform(get("/api/v1/lojas/" + lojaId + "/estoque").with(lojista()).param("apenasBaixo", "true")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRegistros").value(1));
        carrinho();
        mvc.perform(patch("/api/v1/variantes-produto-loja/" + varianteId + "/estoque").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantidade\":0}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/lojas/" + lojaId + "/clientes").with(lojista())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/lojas/" + lojaId + "/carrinhos-abandonados").with(lojista())).andExpect(status().isOk());
    }
}
