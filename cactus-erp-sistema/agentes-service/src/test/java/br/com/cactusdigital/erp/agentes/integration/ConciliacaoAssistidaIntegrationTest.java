package br.com.cactusdigital.erp.agentes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta;
import br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta.ItemExtratoDto;
import br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta.MovimentoDto;
import br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta.Pendencias;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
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

/**
 * Conciliação assistida ponta a ponta contra MySQL real (financeiro e modelo falsos): regras, desempate com teto de
 * tokens, sugestão em tabela própria, aceitar/rejeitar, nunca conciliar sozinho e isolamento por empresa.
 */
@Testcontainers
@SpringBootTest(properties = {"cactus.agentes.conciliacao.max-tokens-rodada=30", "cactus.agentes.conciliacao.max-chamadas-modelo=5"})
class ConciliacaoAssistidaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;

    @MockitoBean ModeloRouter roteador;
    @MockitoBean FinanceiroConciliacaoPorta financeiro;
    @MockitoBean CadastroBaseClient cadastro;
    @MockitoBean br.com.cactusdigital.erp.agentes.anomalia.BiClient bi;
    @MockitoBean br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient financeiroLeitura;
    @MockitoBean br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient estoque;

    MockMvc mvc;
    final AtomicInteger chamadasModelo = new AtomicInteger();
    final AtomicReference<String> respostaModelo = new AtomicReference<>();
    final AtomicReference<String> ultimoPrompt = new AtomicReference<>();

    private static RequestPostProcessor usuario(long empresaId, String... autoridades) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", 7L).claim("login", "tesoureira.bia"))
                .authorities(Arrays.stream(autoridades).map(SimpleGrantedAuthority::new).toArray(GrantedAuthority[]::new));
    }

    private static RequestPostProcessor admin(long empresaId) {
        return usuario(empresaId, "AGENTES_CONSULTAR", "AGENTES_DECIDIR", "AGENTES_GERENCIAR", "CAIXA_CONSULTAR", "CAIXA_MOVIMENTAR");
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        for (String tabela : List.of("conciliacao_sugestao", "agente_proposta_anexo", "agente_proposta", "agente_execucao", "agente_config", "agente_empresa")) {
            jdbc.update("DELETE FROM " + tabela);
        }
        reset(financeiro, roteador);
        chamadasModelo.set(0);
        respostaModelo.set("{\"escolha\":\"B\",\"justificativa\":\"data mais próxima\"}");
        ModeloLinguagem modelo = new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) {
                chamadasModelo.incrementAndGet();
                ultimoPrompt.set(u);
                return new RespostaModelo(respostaModelo.get(), 40, 10);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
        when(roteador.para(any(), any())).thenReturn(modelo);
    }

    private void ligar(long empresaId) throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\"}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/CONCILIACAO_BANCARIA/config").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());
    }

    private static ItemExtratoDto item(long id, String historico, String valor) {
        return new ItemExtratoDto(id, DIA, historico, new BigDecimal(valor));
    }

    private static MovimentoDto mov(long id, String historico, String valor) {
        return new MovimentoDto(id, "ENTRADA", DIA, historico, new BigDecimal(valor));
    }

    private void pendencias(List<ItemExtratoDto> itens, List<MovimentoDto> movimentos) {
        when(financeiro.pendencias(3L)).thenReturn(new Pendencias(itens, movimentos));
    }

    private void gerar(long empresaId) throws Exception {
        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(empresaId))).andExpect(status().isOk());
    }

    @Test
    void iaDesligadaRecusaAGeracao() throws Exception {
        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_IA_DESABILITADA"));
        verify(financeiro, never()).pendencias(anyLong());
    }

    @Test
    void parClaroViraSugestaoSemChamarOModeloENuncaConcilia() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "PIX RECEBIDO NF 004567 PADARIA SOL", "150.00")), List.of(mov(10, "Recebimento NF 4567", "150.00"), mov(11, "Outro", "999.00")));

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sugestoesGeradas").value(1))
                .andExpect(jsonPath("$.desempatesModelo").value(0))
                .andExpect(jsonPath("$.sugestoes[0].extratoItemId").value(1))
                .andExpect(jsonPath("$.sugestoes[0].movimentoId").value(10))
                .andExpect(jsonPath("$.sugestoes[0].situacao").value("PROPOSTA"))
                .andExpect(jsonPath("$.sugestoes[0].pontuacao").value(1.0))
                .andExpect(jsonPath("$.sugestoes[0].justificativa").value(org.hamcrest.Matchers.containsString("documento em comum")));

        assertThat(chamadasModelo.get()).isZero();
        verify(financeiro, never()).conciliar(anyLong(), anyLong());
        assertThat(jdbc.queryForObject("SELECT situacao FROM agente_execucao WHERE agente='CONCILIACAO_BANCARIA'", String.class)).isEqualTo("CONCLUIDA");
    }

    @Test
    void empateVaiAoModeloQueEscolheEExplicaSemPiiNoPrompt() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "PIX JOSE DA SILVA CPF 123.456.789-00", "100.00")), List.of(mov(10, "Venda Jose", "100.00"), mov(11, "Venda Jose", "100.00")));

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sugestoes.length()").value(1))
                .andExpect(jsonPath("$.sugestoes[0].movimentoId").value(11))
                .andExpect(jsonPath("$.sugestoes[0].desempateModelo").value(true))
                .andExpect(jsonPath("$.sugestoes[0].justificativa").value(org.hamcrest.Matchers.containsString("data mais próxima")))
                .andExpect(jsonPath("$.tokensEntrada").value(40));

        assertThat(ultimoPrompt.get()).doesNotContain("JOSE", "Jose", "CPF", "100.00");
        assertThat(jdbc.queryForObject("SELECT tokens_entrada FROM agente_execucao WHERE agente='CONCILIACAO_BANCARIA'", Long.class)).isEqualTo(40L);
    }

    @Test
    void tetoDeTokensDaRodadaImpedeNovasChamadasEFicaNaRegra() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "AAA", "100.00"), item(2, "BBB", "200.00")),
                List.of(mov(10, "AAA", "100.00"), mov(11, "AAA", "100.00"), mov(20, "BBB", "200.00"), mov(21, "BBB", "200.00")));

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoes.length()").value(2)).andExpect(jsonPath("$.desempatesModelo").value(1));

        assertThat(chamadasModelo.get()).isEqualTo(1); // teto 30 tokens: a 1ª chamada gasta 50, a 2ª não acontece
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conciliacao_sugestao WHERE justificativa LIKE '%confira antes de aceitar%'", Integer.class)).isEqualTo(1);
    }

    @Test
    void semModeloDisponivelAindaSugerePelasRegras() throws Exception {
        ligar(1);
        when(roteador.para(any(), any())).thenThrow(new BusinessException(AgentesErrorCode.MODELO_INDISPONIVEL));
        pendencias(List.of(item(1, "AAA", "100.00")), List.of(mov(10, "AAA", "100.00"), mov(11, "AAA", "100.00")));

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/gerar?contaBancariaId=3").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoes.length()").value(1))
                .andExpect(jsonPath("$.sugestoes[0].desempateModelo").value(false));
    }

    @Test
    void aceitarConciliaNoFinanceiroERejeitarNaoConcilia() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "AAA", "100.00"), item(2, "BBB", "50.00")), List.of(mov(10, "AAA", "100.00"), mov(20, "BBB", "50.00")));
        gerar(1);
        long idAceita = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao WHERE extrato_item_id=1", Long.class);
        long idRejeitada = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao WHERE extrato_item_id=2", Long.class);

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + idAceita + "/aceitar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ACEITA")).andExpect(jsonPath("$.decididoPor").value("tesoureira.bia"));
        verify(financeiro).conciliar(1L, 10L);

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + idRejeitada + "/rejeitar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"é outro depósito\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("REJEITADA")).andExpect(jsonPath("$.motivo").value("é outro depósito"));
        verify(financeiro, never()).conciliar(2L, 20L);

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + idAceita + "/aceitar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_SUGESTAO_SITUACAO_INVALIDA"));
    }

    @Test
    void financeiroRecusarDeixaAPropostaComOErro() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "AAA", "100.00")), List.of(mov(10, "AAA", "100.00")));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao", Long.class);
        doThrow(new IllegalStateException("movimento já conciliado")).when(financeiro).conciliar(1L, 10L);

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + id + "/aceitar").with(admin(1))).andExpect(status().isBadGateway());

        mvc.perform(get("/api/v1/agentes/conciliacao/sugestoes/" + id).with(admin(1)))
                .andExpect(jsonPath("$.situacao").value("PROPOSTA")).andExpect(jsonPath("$.erroAplicacao").value(org.hamcrest.Matchers.containsString("já conciliado")));
    }

    @Test
    void novaRodadaRecalculaAsAbertasEnaoRepropoeAsRejeitadas() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "AAA", "100.00"), item(2, "BBB", "50.00")), List.of(mov(10, "AAA", "100.00"), mov(20, "BBB", "50.00")));
        gerar(1);
        long rejeitada = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao WHERE extrato_item_id=2", Long.class);
        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + rejeitada + "/rejeitar").with(admin(1))).andExpect(status().isOk());

        gerar(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conciliacao_sugestao WHERE situacao='PROPOSTA'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conciliacao_sugestao WHERE situacao='REJEITADA'", Integer.class)).isEqualTo(1);
        mvc.perform(get("/api/v1/agentes/conciliacao/sugestoes?situacao=PROPOSTA").with(admin(1)))
                .andExpect(jsonPath("$.conteudo.length()").value(1)).andExpect(jsonPath("$.conteudo[0].extratoItemId").value(1));
    }

    @Test
    void sugestaoDeUmaEmpresaNaoApareceNemSeDecideParaOutra() throws Exception {
        ligar(1);
        ligar(2);
        pendencias(List.of(item(1, "AAA", "100.00")), List.of(mov(10, "AAA", "100.00")));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao", Long.class);

        mvc.perform(get("/api/v1/agentes/conciliacao/sugestoes").with(admin(2))).andExpect(jsonPath("$.conteudo.length()").value(0));
        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + id + "/aceitar").with(admin(2))).andExpect(status().isNotFound());
        verify(financeiro, never()).conciliar(anyLong(), anyLong());
    }

    @Test
    void aceitarExigePermissaoDeMovimentarCaixa() throws Exception {
        ligar(1);
        pendencias(List.of(item(1, "AAA", "100.00")), List.of(mov(10, "AAA", "100.00")));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM conciliacao_sugestao", Long.class);

        mvc.perform(post("/api/v1/agentes/conciliacao/sugestoes/" + id + "/aceitar").with(usuario(1, "AGENTES_DECIDIR", "AGENTES_CONSULTAR")))
                .andExpect(status().isForbidden());
        verify(financeiro, never()).conciliar(anyLong(), anyLong());
    }
}
