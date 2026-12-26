package br.com.cactusdigital.erp.vendas.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.vendas.client.ContabilidadeClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** GET /vendas/{id}/frete com MySQL real: 204 quando a venda não tem frete, 404 quando a venda não existe, 200 depois de definido. */
@Testcontainers
@SpringBootTest
class FreteVendaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean ContabilidadeClient contabilidadeClient;

    @Autowired WebApplicationContext contexto;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        Mockito.reset(estoqueClient, financeiroClient, contabilidadeClient);
    }

    private static RequestPostProcessor vendedor() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(
                new SimpleGrantedAuthority("VENDAS_VENDER"), new SimpleGrantedAuthority("VENDAS_GERENCIAR"),
                new SimpleGrantedAuthority("VENDAS_CONSULTAR"), new SimpleGrantedAuthority("VENDAS_ORCAR"),
                new SimpleGrantedAuthority("VENDAS_CANCELAR"));
    }

    private String enviar(String url, String json) throws Exception {
        return mvc.perform(post(url).with(vendedor()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static long id(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        assertThat(m.find()).as("id em %s", json).isTrue();
        return Long.parseLong(m.group(1));
    }

    /** Venda RASCUNHO sem itens e sem frete; devolve o id. */
    private long vendaSemFrete() throws Exception {
        long condicao = id(enviar("/api/v1/condicoes-pagamento", """
                {"nome":"FRT 1x","situacao":"ATIVO","parcelas":[{"parcela":1,"dias":30}]}
                """));
        long vendedor = id(enviar("/api/v1/vendedores", """
                {"colaboradorId":%d,"situacao":"ATIVO"}
                """.formatted(System.nanoTime() % 1_000_000)));
        return id(enviar("/api/v1/vendas", """
                {"empresaId":1,"condicoesPagamentoId":%d,"notaFiscalTipoId":1,"vendedorId":%d,"clienteId":1,"formaPagamentoId":1}
                """.formatted(condicao, vendedor)));
    }

    @Test
    void vendaSemFreteDevolve204SemCorpo() throws Exception {
        long venda = vendaSemFrete();

        mvc.perform(get("/api/v1/vendas/" + venda + "/frete").with(vendedor()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void vendaInexistenteDevolve404() throws Exception {
        mvc.perform(get("/api/v1/vendas/999999999/frete").with(vendedor()))
                .andExpect(status().isNotFound());
    }

    @Test
    void vendaComFreteDevolve200ComOFrete() throws Exception {
        long venda = vendaSemFrete();
        mvc.perform(put("/api/v1/vendas/" + venda + "/frete").with(vendedor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transportadoraId\":1,\"placa\":\"ABC1D23\",\"ufPlaca\":\"PE\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/vendas/" + venda + "/frete").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"placa\":\"ABC1D23\"")));
    }
}
