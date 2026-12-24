package br.com.cactusdigital.erp.compras.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.ContabilidadeClient;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.client.FiscalClient;
import br.com.cactusdigital.erp.compras.service.NfeSintetica;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@SpringBootTest
class ImportacaoNfeIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean FiscalClient fiscalClient;
    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean ContabilidadeClient contabilidadeClient;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(new CadastroClient.Empresa(1L, NfeSintetica.CNPJ_EMPRESA));
        when(cadastroClient.buscarFornecedorPorDocumento(NfeSintetica.CNPJ_EMITENTE))
                .thenReturn(Optional.of(new CadastroClient.Fornecedor(5L, "Fornecedor", NfeSintetica.CNPJ_EMITENTE)));
        when(cadastroClient.buscarProdutoPorGtin(anyString())).thenAnswer(c -> switch (c.<String>getArgument(0)) {
            case "7890000000017" -> Optional.of(new CadastroClient.Produto(100L, "Em caixa", "7890000000017"));
            case "7890000000024" -> Optional.of(new CadastroClient.Produto(200L, "Avulso", "7890000000024"));
            default -> Optional.empty();
        });
        when(cadastroClient.buscarProduto(anyLong()))
                .thenAnswer(c -> new CadastroClient.Produto(c.getArgument(0), "Produto", null));
        when(fiscalClient.situacaoPorChave(anyLong(), anyString())).thenReturn(Optional.empty());
    }

    private static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L)).authorities(
                new SimpleGrantedAuthority("COMPRAS_GERENCIAR"), new SimpleGrantedAuthority("COMPRAS_RECEBER"),
                new SimpleGrantedAuthority("COMPRAS_CONSULTAR"));
    }

    private MvcResult chamar(AbstractMockHttpServletRequestBuilder<?> requisicao) throws Exception {
        return mvc.perform(requisicao.with(operador())).andReturn();
    }

    private String ok(AbstractMockHttpServletRequestBuilder<?> requisicao) throws Exception {
        MvcResult r = chamar(requisicao);
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isBetween(200, 204);
        return r.getResponse().getContentAsString();
    }

    private AbstractMockHttpServletRequestBuilder<?> upload(String xml) {
        return multipart("/api/v1/importacoes-nfe")
                .file(new MockMultipartFile("arquivo", "nfe.xml", "application/xml", NfeSintetica.bytes(xml)))
                .param("empresaId", "1");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String corpo) {
        return b.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private static long numero(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertThat(m.find()).as("%s em %s", regex, json).isTrue();
        return Long.parseLong(m.group(1));
    }

    @Test
    void previaCasaPorGtinComFatorEPermiteVinculoManual() throws Exception {
        String previa = ok(upload(NfeSintetica.xml(10)));
        long id = numero(previa, "^\\{\"id\":(\\d+)");
        // caixa: achada pelo GTIN da unidade tributável, fator 12; 2 CX = 24 un
        assertThat(previa).containsPattern("\"produtoId\":100,\"fatorConversao\":12(\\.0+)?,\"vinculo\":\"GTIN\"")
                .containsPattern("\"quantidadeEstoque\":24(\\.0+)?,")
                .contains("\"fornecedorId\":5", "\"situacao\":\"PENDENTE\"");
        // reenviar o mesmo arquivo devolve a mesma prévia, sem duplicar
        assertThat(numero(ok(upload(NfeSintetica.xml(10))), "^\\{\"id\":(\\d+)")).isEqualTo(id);

        long itemId = jdbc.queryForObject("SELECT id FROM importacao_nfe_item WHERE importacao_id = ? AND numero_item = 2",
                Long.class, id);
        String vinculada = ok(json(put("/api/v1/importacoes-nfe/" + id + "/itens/" + itemId),
                "{\"produtoId\":300,\"fatorConversao\":2}"));
        assertThat(vinculada).containsPattern("\"produtoId\":300,\"fatorConversao\":2(\\.0+)?,\"vinculo\":\"MANUAL\"");
        assertThat(ok(post("/api/v1/importacoes-nfe/" + id + "/revincular"))).contains("\"produtoId\":300");
        assertThat(ok(get("/api/v1/importacoes-nfe").param("busca", "ficticio"))).contains("\"totalRegistros\":1");
    }

    @Test
    void recusaNotaDeOutraEmpresaECancelada() throws Exception {
        assertThat(chamar(upload(NfeSintetica.xml(11).replace(NfeSintetica.CNPJ_EMPRESA, "33333333000191")))
                .getResponse().getStatus()).isEqualTo(422);
        when(fiscalClient.situacaoPorChave(anyLong(), anyString())).thenReturn(Optional.of("CANCELADA"));
        assertThat(chamar(upload(NfeSintetica.xml(12))).getResponse().getStatus()).isEqualTo(422);
    }
}
