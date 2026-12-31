package br.com.cactusdigital.erp.vendas.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.common.outbox.DespachanteContabil;
import br.com.cactusdigital.erp.common.outbox.EnvioContabil;
import br.com.cactusdigital.erp.common.outbox.GatilhoContabil;
import br.com.cactusdigital.erp.common.outbox.OperacaoContabil;
import br.com.cactusdigital.erp.vendas.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.vendas.event.EstornoContabilSolicitadoEvent;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Outbox contábil com MySQL real: atomicidade, retentativa com espera, ordem por fato e recusa definitiva. */
@Testcontainers
@SpringBootTest
class OutboxContabilIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean EnvioContabil envio;
    /** Sem o disparo pós-commit: o teste decide quando despachar. */
    @MockitoBean GatilhoContabil gatilho;

    @Autowired DespachanteContabil despachante;
    @Autowired ApplicationEventPublisher eventos;
    @Autowired TransactionTemplate transacao;
    @Autowired JdbcTemplate jdbc;
    @Autowired WebApplicationContext contexto;
    MockMvc mvc;

    @BeforeEach
    void limpar() {
        Mockito.reset(envio);
        jdbc.update("DELETE FROM outbox_contabil");
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static ContabilizacaoSolicitadaEvent venda(long origem) {
        return new ContabilizacaoSolicitadaEvent(1L, "VENDA_FATURADA", origem, new BigDecimal("10.50"),
                LocalDate.of(2026, 12, 31), "1");
    }

    private void publicar(Object evento) {
        transacao.executeWithoutResult(s -> eventos.publishEvent(evento));
    }

    private void vencerTudo() {
        jdbc.update("UPDATE outbox_contabil SET proxima_tentativa = '2000-01-01'");
    }

    private String situacoes() {
        return String.join(",", jdbc.queryForList(
                "SELECT CONCAT(operacao, ':', situacao, ':', tentativas) FROM outbox_contabil ORDER BY id",
                String.class));
    }

    @Test
    void rollbackDoFatoNaoDeixaMensagem() {
        transacao.executeWithoutResult(s -> {
            eventos.publishEvent(venda(1));
            s.setRollbackOnly();
        });

        assertThat(situacoes()).isEmpty();
    }

    @Test
    void foraDoArTentaDeNovoSemPerderNemInverterAOrdem() {
        publicar(venda(2));
        publicar(new EstornoContabilSolicitadoEvent(1L, "VENDA_FATURADA", 2L, "cancelada"));
        doThrow(new ResourceAccessException("fora do ar")).when(envio).enviar(any(), any());

        despachante.despachar();
        despachante.despachar(); // ainda na espera: não repete

        assertThat(situacoes()).isEqualTo("CONTABILIZAR:PENDENTE:1,ESTORNAR:PENDENTE:0");

        Mockito.reset(envio);
        vencerTudo();
        despachante.despachar();

        assertThat(situacoes()).isEqualTo("CONTABILIZAR:ENVIADO:2,ESTORNAR:ENVIADO:1");
        var ordem = ArgumentCaptor.forClass(OperacaoContabil.class);
        var corpo = ArgumentCaptor.forClass(String.class);
        Mockito.verify(envio, Mockito.times(2)).enviar(ordem.capture(), corpo.capture());
        assertThat(ordem.getAllValues())
                .containsExactly(OperacaoContabil.CONTABILIZAR, OperacaoContabil.ESTORNAR);
        assertThat(corpo.getAllValues().getFirst()).contains("\"dataLancamento\":\"2026-12-31\"", "\"valor\":10.50");
    }

    @Test
    void recusaDeNegocioEncerraFicaVisivelEPodeSerReenviada() throws Exception {
        publicar(venda(3));
        doThrow(HttpClientErrorException.create(HttpStatus.UNPROCESSABLE_ENTITY, "x", HttpHeaders.EMPTY,
                "sem regra".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8))
                .when(envio).enviar(any(), any());

        despachante.despachar();

        assertThat(situacoes()).isEqualTo("CONTABILIZAR:RECUSADO:1");
        mvc.perform(get("/api/v1/envios-contabeis?empresaId=1&situacao=RECUSADO").with(com("CONTABIL_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].ultimoErro").value("HTTP 422 sem regra"));

        Mockito.reset(envio);
        Long id = jdbc.queryForObject("SELECT id FROM outbox_contabil", Long.class);
        mvc.perform(post("/api/v1/envios-contabeis/" + id + "/reenviar").with(com("CONTABIL_LANCAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ENVIADO"));
    }

    private static RequestPostProcessor com(String autoridade) {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority(autoridade));
    }
}
