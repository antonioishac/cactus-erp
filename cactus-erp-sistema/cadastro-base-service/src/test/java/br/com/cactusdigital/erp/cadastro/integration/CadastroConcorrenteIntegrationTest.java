package br.com.cactusdigital.erp.cadastro.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Cadastros simultâneos e numeração fiscal: nada de número repetido nem documento duplicado. */
@Testcontainers
@SpringBootTest
class CadastroConcorrenteIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("CADASTRO_EMPRESA_EDITAR"),
                new SimpleGrantedAuthority("CADASTRO_CLIENTE_CRIAR"), new SimpleGrantedAuthority("CADASTRO_CLIENTE_EXCLUIR"),
                new SimpleGrantedAuthority("CADASTRO_CLIENTE_CONSULTAR"), new SimpleGrantedAuthority("CADASTRO_FORNECEDOR_CRIAR"));
    }

    @Test
    void usuarioNaoAlteraConfiguracaoDeOutraEmpresa() throws Exception {
        mvc.perform(put("/api/v1/empresas/2/configuracao-fiscal")
                        .with(jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                                .authorities(new SimpleGrantedAuthority("CADASTRO_EMPRESA_EDITAR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ambienteFiscal\":\"HOMOLOGACAO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void reservasSimultaneasDeNumeroDeNotaNuncaSeRepetem() throws Exception {
        mvc.perform(put("/api/v1/empresas/1/configuracao-fiscal").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ambienteFiscal\":\"HOMOLOGACAO\",\"serieNfe\":\"1\",\"proximoNumeroNfe\":100}"))
                .andExpect(status().isOk());

        List<String> respostas = emParalelo(8, () -> post("/api/v1/empresas/1/configuracao-fiscal/reservar-numero-nfe"));

        assertThat(respostas).allMatch(r -> r.startsWith("200"));
        assertThat(respostas.stream().map(r -> campo(r, "proximoNumeroNfe")).toList()).doesNotHaveDuplicates().hasSize(8);
    }

    @Test
    void salvarAConfiguracaoSemNumeracaoNaoApagaNemVoltaOContador() throws Exception {
        salvarConfiguracao("{\"ambienteFiscal\":\"HOMOLOGACAO\",\"serieCte\":\"2\",\"proximoNumeroCte\":500}");
        assertThat(enviar(post("/api/v1/empresas/1/configuracao-fiscal/reservar-numero-cte"))).startsWith("200");

        String salva = salvarConfiguracao("{\"ambienteFiscal\":\"HOMOLOGACAO\",\"serieNfe\":\"1\"}");

        assertThat(salva).contains("\"serieCte\":\"2\"", "\"proximoNumeroCte\":501");
    }

    private String salvarConfiguracao(String corpo) throws Exception {
        String resposta = enviar(put("/api/v1/empresas/1/configuracao-fiscal").contentType(MediaType.APPLICATION_JSON)
                .content(corpo));
        assertThat(resposta).startsWith("200");
        return resposta;
    }

    @Test
    void mesmoCpfCadastradoEmParaleloCriaUmClienteSo() throws Exception {
        List<String> respostas = emParalelo(6, () -> cliente("Maria", "11144477735"));

        assertThat(respostas).filteredOn(r -> r.startsWith("201")).hasSize(1);
        assertThat(respostas).filteredOn(r -> !r.startsWith("201")).allMatch(r -> r.startsWith("409"));
    }

    @Test
    void quemJaEClientePodeSerCadastradoComoFornecedor() throws Exception {
        assertThat(enviar(cliente("João", "52998224725"))).startsWith("201");

        String fornecedor = enviar(post("/api/v1/fornecedores").contentType(MediaType.APPLICATION_JSON)
                .content(pessoa("João", "52998224725")));

        assertThat(fornecedor).startsWith("201");
    }

    @Test
    void anonimizarClienteApagaOsDadosPessoaisEBarraQuemTemOutroPapel() throws Exception {
        String criado = enviar(cliente("Carla Souza", "39053344705"));
        assertThat(criado).startsWith("201");
        long id = campo(criado, "id");

        assertThat(enviar(post("/api/v1/clientes/{id}/anonimizar", id))).startsWith("204");

        String depois = enviar(get("/api/v1/clientes/{id}", id));
        assertThat(depois).contains("Cliente anonimizado #" + id).doesNotContain("Carla", "39053344705", "Rua A");
        assertThat(depois).contains("\"situacao\":\"INATIVO\"");
        // o CPF liberado pode ser cadastrado de novo
        assertThat(enviar(cliente("Carla Souza", "39053344705"))).startsWith("201");

        String duplo = enviar(cliente("Davi", "12345678909"));
        assertThat(duplo).startsWith("201");
        assertThat(enviar(post("/api/v1/fornecedores").contentType(MediaType.APPLICATION_JSON).content(pessoa("Davi", "12345678909"))))
                .startsWith("201");
        assertThat(enviar(post("/api/v1/clientes/{id}/anonimizar", campo(duplo, "id")))).startsWith("422");
    }

    @Test
    void documentoInvalidoERecusadoEBooleanoOmitidoDizOCampo() throws Exception {
        assertThat(enviar(cliente("Zeca", "11111111111"))).startsWith("422").contains("CPF inválido");

        String semPrincipal = enviar(post("/api/v1/clientes").contentType(MediaType.APPLICATION_JSON)
                .content(pessoa("Zeca", "52998224725").replace("\"principal\":true,", "")));

        assertThat(semPrincipal).startsWith("400").contains("enderecos[0].principal");
    }

    private static MockHttpServletRequestBuilder cliente(String nome, String cpf) {
        return post("/api/v1/clientes").contentType(MediaType.APPLICATION_JSON).content(pessoa(nome, cpf));
    }

    private static String pessoa(String nome, String cpf) {
        return """
                {"nome":"%s","tipoPessoa":"FISICA","cpf":"%s","situacao":"ATIVO",
                 "enderecos":[{"logradouro":"Rua A","uf":"SP","principal":true,"entrega":false,"cobranca":false,"correspondencia":false}]}
                """.formatted(nome, cpf);
    }

    private static long campo(String resposta, String nome) {
        Matcher m = Pattern.compile("\"" + nome + "\":(\\d+)").matcher(resposta);
        assertThat(m.find()).as(resposta).isTrue();
        return Long.parseLong(m.group(1));
    }

    /** "status corpo" da resposta. */
    private String enviar(MockHttpServletRequestBuilder requisicao) throws Exception {
        var resposta = mvc.perform(requisicao.with(admin())).andReturn().getResponse();
        return resposta.getStatus() + " " + resposta.getContentAsString();
    }

    private List<String> emParalelo(int threads, java.util.function.Supplier<MockHttpServletRequestBuilder> requisicao)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<String>> futuros = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futuros.add(pool.submit(() -> {
                largada.await();
                return enviar(requisicao.get());
            }));
        }
        largada.countDown();
        List<String> respostas = new ArrayList<>();
        for (Future<String> f : futuros) {
            respostas.add(f.get());
        }
        pool.shutdown();
        return respostas;
    }
}
