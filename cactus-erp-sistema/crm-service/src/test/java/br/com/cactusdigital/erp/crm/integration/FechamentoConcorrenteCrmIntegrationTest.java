package br.com.cactusdigital.erp.crm.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Lead convertido uma vez só e oportunidade fechada uma vez só, mesmo com requisições simultâneas. */
@Testcontainers
@SpringBootTest
class FechamentoConcorrenteCrmIntegrationTest {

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
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor vendedor() {
        return jwt().authorities(new SimpleGrantedAuthority("CRM_PROSPECTAR"), new SimpleGrantedAuthority("CRM_CONSULTAR"));
    }

    @Test
    void conversoesSimultaneasDoLeadAceitamApenasUma() throws Exception {
        long lead = criar(json("/api/v1/leads", "{\"nome\":\"Lead\"}"));
        mvc.perform(post("/api/v1/leads/" + lead + "/qualificar").with(vendedor())).andExpect(status().isOk());

        List<Integer> codigos = emParalelo(6,
                i -> json("/api/v1/leads/" + lead + "/converter", "{\"clienteId\":%d}".formatted(i + 1)));

        assertThat(codigos).filteredOn(c -> c == 200).as("conversões aceitas").hasSize(1);
        assertThat(codigos).filteredOn(c -> c != 200).containsOnly(409);
    }

    @Test
    void ganhoEPerdaSimultaneosFechamAOportunidadeUmaVez() throws Exception {
        long aberto = estagio("Proposta", "ABERTO");
        long ganho = estagio("Ganho", "GANHO");
        long perdido = estagio("Perdido", "PERDIDO");
        long oportunidade = criar(json("/api/v1/oportunidades",
                "{\"nome\":\"Venda\",\"clienteId\":1,\"estagioFunilId\":%d}".formatted(aberto)));

        List<Integer> codigos = emParalelo(6, i -> json("/api/v1/oportunidades/" + oportunidade + "/mover-estagio",
                i % 2 == 0 ? "{\"estagioFunilId\":%d}".formatted(ganho)
                        : "{\"estagioFunilId\":%d,\"motivoPerda\":\"preço\"}".formatted(perdido)));

        assertThat(codigos).filteredOn(c -> c == 200).as("fechamentos aceitos").hasSize(1);
        assertThat(codigos).filteredOn(c -> c != 200).containsOnly(409);
    }

    @Test
    void reabreSoOportunidadeFechadaEFiltraAgendaAtrasada() throws Exception {
        long aberto = estagio("Contato", "ABERTO");
        long ganho = estagio("Fechado", "GANHO");
        long oportunidade = criar(json("/api/v1/oportunidades",
                "{\"nome\":\"Reabrir\",\"clienteId\":1,\"estagioFunilId\":%d}".formatted(aberto)));
        RequestPostProcessor gerente = jwt().authorities(new SimpleGrantedAuthority("CRM_GERENCIAR"));
        String reabrir = "/api/v1/oportunidades/" + oportunidade + "/reabrir";
        String corpo = "{\"estagioFunilId\":%d}".formatted(aberto);

        mvc.perform(json(reabrir, corpo).with(gerente)).andExpect(status().isConflict());
        mvc.perform(json("/api/v1/oportunidades/" + oportunidade + "/mover-estagio",
                "{\"estagioFunilId\":%d}".formatted(ganho)).with(vendedor())).andExpect(status().isOk());
        mvc.perform(json(reabrir, corpo).with(vendedor())).andExpect(status().isForbidden());
        mvc.perform(json(reabrir, corpo).with(gerente)).andExpect(status().isOk());

        long atividade = criar(json("/api/v1/atividades",
                "{\"oportunidadeId\":%d,\"tipo\":\"%s\",\"dataHora\":\"2000-01-01T10:00:00Z\"}"
                        .formatted(oportunidade, br.com.cactusdigital.erp.crm.entity.TipoAtividade.values()[0])));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/atividades?atrasadas=true&concluida=false&oportunidadeId=" + oportunidade)
                        .with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.conteudo[0].id").value((int) atividade));
    }

    private long estagio(String nome, String encerramento) {
        jdbc.update("INSERT INTO estagio_funil (nome, ordem, tipo_encerramento, situacao, data_criacao, data_atualizacao) "
                + "VALUES (?,1,?,'A',NOW(6),NOW(6))", nome, encerramento);
        return jdbc.queryForObject("SELECT MAX(id) FROM estagio_funil", Long.class);
    }

    private static MockHttpServletRequestBuilder json(String url, String corpo) {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private long criar(MockHttpServletRequestBuilder requisicao) throws Exception {
        String criado = mvc.perform(requisicao.with(vendedor()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criado);
        assertThat(m.find()).isTrue();
        return Long.parseLong(m.group(1));
    }

    private List<Integer> emParalelo(int threads, IntFunction<MockHttpServletRequestBuilder> requisicao) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int indice = i;
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(requisicao.apply(indice).with(vendedor())).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        List<Integer> codigos = new ArrayList<>();
        for (Future<Integer> r : respostas) {
            codigos.add(r.get());
        }
        pool.shutdown();
        return codigos;
    }
}
