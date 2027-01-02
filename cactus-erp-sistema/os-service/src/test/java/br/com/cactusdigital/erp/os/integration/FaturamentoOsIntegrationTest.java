package br.com.cactusdigital.erp.os.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.os.client.EstoqueClient;
import br.com.cactusdigital.erp.os.client.FinanceiroClient;
import br.com.cactusdigital.erp.os.exception.OsErrorCode;
import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Encerramento da OS: peças e título, compensação na falha e estorno na reabertura. */
@Testcontainers
@SpringBootTest
class FaturamentoOsIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean EstoqueClient estoque;
    @MockitoBean FinanceiroClient financeiro;
    @MockitoBean br.com.cactusdigital.erp.os.client.ProdutoCadastroClient cadastro;
    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        when(estoque.empresaDoDeposito(5L)).thenReturn(1L);
    }

    @Test
    void encerraBaixandoPecaEGerandoParcelasEReabreEstornando() throws Exception {
        long osId = criarOsComPeca();

        enviar(post("/api/v1/os-aberturas/" + osId + "/encerrar")).andExpect(status().is(422));
        encerrar(osId).andExpect(status().isOk());
        assertThat(codigoStatus(osId)).isEqualTo("FN");
        long aberta = jdbc.queryForObject("SELECT id FROM os_status WHERE codigo = 'AB'", Long.class);
        enviar(post("/api/v1/os-aberturas/" + osId + "/status/" + aberta)).andExpect(status().isConflict());

        var titulos = ArgumentCaptor.forClass(FinanceiroClient.Titulos.class);
        verify(financeiro).gerar(titulos.capture());
        assertThat(titulos.getValue().parcelas()).hasSize(3);
        assertThat(titulos.getValue().parcelas().stream().map(FinanceiroClient.Parcela::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100");
        assertThat(contar(osId)).isEqualTo(1);

        doThrow(new ConflictException(OsErrorCode.TITULO_COM_BAIXA)).when(financeiro).cancelar(osId);
        reabrir(osId).andExpect(status().isConflict());
        verify(estoque, never()).devolver(any(), any(), any(), any(), any(), anyBoolean());
        assertThat(contar(osId)).isEqualTo(1);

        doNothing().when(financeiro).cancelar(osId);
        reabrir(osId).andExpect(status().isOk());
        verify(estoque).devolver(any(), any(), any(), any(), any(), eq(false));
        assertThat(contar(osId)).isZero();
        assertThat(codigoStatus(osId)).isNotIn("FN", "EN", "CA");
    }

    private String codigoStatus(long osId) {
        return jdbc.queryForObject("SELECT s.codigo FROM os_abertura a JOIN os_status s ON s.id = a.os_status_id "
                + "WHERE a.id = ?", String.class, osId);
    }

    @Test
    void itemConsultaOCadastroForaDaTransacaoENadaEGravadoSeEleFalhar() throws Exception {
        long osId = criarOsComPeca();
        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(c -> {
            emTransacao.set(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            throw new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE);
        }).when(cadastro).exigirAtivo(8L);

        enviar(post("/api/v1/os-aberturas/" + osId + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"PRODUTO\",\"produtoId\":8,\"quantidade\":1,\"valorUnitario\":10}"))
                .andExpect(status().isBadGateway());

        assertThat(emTransacao).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM os_produto_servico WHERE os_abertura_id = ?",
                Integer.class, osId)).isEqualTo(1);
    }

    @Test
    void falhaNoFinanceiroDevolveAPecaEMantemAOsAberta() throws Exception {
        long osId = criarOsComPeca();
        doThrow(new BusinessException(OsErrorCode.FALHA_INTEGRACAO_FINANCEIRO)).when(financeiro).gerar(any());

        encerrar(osId).andExpect(status().isBadGateway());

        verify(estoque).devolver(any(), any(), any(), any(), any(), eq(true));
        verify(financeiro).cancelar(anyLong());
        assertThat(contar(osId)).isZero();
        assertThat(jdbc.queryForObject("SELECT data_fim IS NULL FROM os_abertura WHERE id = ?", Boolean.class, osId)).isTrue();
    }

    @Test
    void compensacaoQueFalhaFicaPendenteEARepeticaoDesfazAntesDeEncerrar() throws Exception {
        long osId = criarOsComPeca();
        doThrow(new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE)).when(estoque)
                .baixar(any(), any(), any(), any(), any());
        doThrow(new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE)).when(estoque)
                .devolver(any(), any(), any(), any(), any(), anyBoolean());

        encerrar(osId).andExpect(status().isBadGateway());

        assertThat(contar(osId)).isEqualTo(1);
        verify(financeiro, never()).gerar(any());

        reset(estoque, financeiro);
        when(estoque.empresaDoDeposito(5L)).thenReturn(1L);
        encerrar(osId).andExpect(status().isOk());

        verify(financeiro).cancelar(osId);
        verify(estoque).devolver(any(), any(), any(), any(), any(), eq(true));
        verify(estoque).baixar(any(), any(), any(), any(), any());
        verify(financeiro).gerar(any());
        assertThat(contar(osId)).isEqualTo(1);
        encerrar(osId).andExpect(status().isConflict());
        verify(financeiro).gerar(any());
    }

    @Test
    void operacaoEmAndamentoBloqueiaEAReaberturaRepeteADevolucao() throws Exception {
        long osId = criarOsComPeca();
        jdbc.update("UPDATE os_abertura SET operacao_iniciada_em = UTC_TIMESTAMP(6) + INTERVAL 1 DAY WHERE id = ?", osId);
        encerrar(osId).andExpect(status().isConflict());
        reabrir(osId).andExpect(status().isConflict());
        jdbc.update("UPDATE os_abertura SET operacao_iniciada_em = NULL WHERE id = ?", osId);
        encerrar(osId).andExpect(status().isOk());

        doThrow(new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE)).when(estoque)
                .devolver(any(), any(), any(), any(), any(), anyBoolean());
        reabrir(osId).andExpect(status().isBadGateway());
        assertThat(contar(osId)).isEqualTo(1);

        doNothing().when(estoque).devolver(any(), any(), any(), any(), any(), anyBoolean());
        reabrir(osId).andExpect(status().isOk());
        assertThat(contar(osId)).isZero();
    }

    @Test
    void recusaMaisParcelasQueCentavosSemMovimentarEstoque() throws Exception {
        long osId = criarOsComPeca();
        jdbc.update("UPDATE os_abertura SET valor_total = 0.02 WHERE id = ?", osId);

        encerrar(osId).andExpect(status().is(422));

        verify(estoque, never()).baixar(any(), any(), any(), any(), any());
        verify(financeiro, never()).gerar(any());
    }

    private ResultActions encerrar(long osId) throws Exception {
        return enviar(post("/api/v1/os-aberturas/" + osId + "/encerrar")
                .contentType(MediaType.APPLICATION_JSON).content("{\"depositoId\":5,\"parcelas\":3}"));
    }

    private ResultActions reabrir(long osId) throws Exception {
        return enviar(post("/api/v1/os-aberturas/" + osId + "/reabrir")
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"ajuste\"}"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder requisicao) throws Exception {
        return mvc.perform(requisicao.with(jwt().authorities(
                new SimpleGrantedAuthority("OS_ABRIR"), new SimpleGrantedAuthority("OS_GERENCIAR"))));
    }

    private int contar(long osId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM os_baixa_estoque WHERE os_abertura_id = ?", Integer.class, osId);
    }

    private long criarOsComPeca() throws Exception {
        jdbc.update("INSERT INTO os_status (nome, situacao, data_criacao, data_atualizacao) VALUES ('Aberta','A',NOW(6),NOW(6))");
        long statusId = jdbc.queryForObject("SELECT MAX(id) FROM os_status", Long.class);
        String criada = enviar(post("/api/v1/os-aberturas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"osStatusId\":%d,\"empresaId\":1,\"clienteId\":1}".formatted(statusId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criada);
        assertThat(m.find()).isTrue();
        long osId = Long.parseLong(m.group(1));
        enviar(post("/api/v1/os-aberturas/" + osId + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"PRODUTO\",\"produtoId\":9,\"quantidade\":2,\"valorUnitario\":50}"))
                .andExpect(status().isCreated());
        return osId;
    }
}
