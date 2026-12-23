package br.com.cactusdigital.erp.agentes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.imagem.AgenteImagensProduto;
import br.com.cactusdigital.erp.agentes.imagem.BaixadorImagem;
import br.com.cactusdigital.erp.agentes.imagem.CandidataImagem;
import br.com.cactusdigital.erp.agentes.imagem.OpenFoodFactsFonte;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.service.ExecucaoService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * Agente de imagens ponta a ponta contra MySQL real, com modelo, fonte, download e cadastro falsos: o que está em teste
 * é o nosso contrato (IA opcional, política, aprovação humana, auditoria, desfazer, isolamento por empresa).
 */
@Testcontainers
@SpringBootTest
class AgentesIntegrationTest {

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
    @Autowired ExecucaoService execucao;
    @Autowired AgenteExecucaoRepository execucoes;

    @MockitoBean ModeloRouter roteador;
    @MockitoBean CadastroBaseClient cadastro;
    @MockitoBean BaixadorImagem baixador;
    @MockitoBean OpenFoodFactsFonte openFoodFacts;
    @MockitoBean br.com.cactusdigital.erp.agentes.anomalia.BiClient bi;
    @MockitoBean br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient financeiro;
    @MockitoBean br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient estoque;

    MockMvc mvc;
    final AtomicReference<String> respostaVisao = new AtomicReference<>();

    private static RequestPostProcessor usuario(long empresaId, String... autoridades) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", 7L).claim("login", "gerente.ana"))
                .authorities(java.util.Arrays.stream(autoridades).map(SimpleGrantedAuthority::new).toArray(org.springframework.security.core.GrantedAuthority[]::new));
    }

    private static RequestPostProcessor admin(long empresaId) {
        return usuario(empresaId, "AGENTES_CONSULTAR", "AGENTES_DECIDIR", "AGENTES_GERENCIAR");
    }

    @BeforeEach
    void preparar() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        for (String tabela : List.of("agente_proposta_anexo", "agente_proposta", "agente_execucao", "agente_config", "agente_empresa")) {
            jdbc.update("DELETE FROM " + tabela);
        }
        respostaVisao.set("{\"corresponde\": true, \"confianca\": 0.95, \"problemas\": [], \"motivo\": \"mesma marca e sabor\"}");
        ModeloLinguagem modelo = new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) { return new RespostaModelo("{}", 10, 5); }
            @Override public RespostaModelo conversarComFerramentas(String s, String u, Object f) {
                return new RespostaModelo("Você vendeu R$ 100,00.", 300, 40);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) {
                return new RespostaModelo(respostaVisao.get(), 100, 20);
            }
        };
        when(roteador.para(any(), any())).thenReturn(modelo);

        when(cadastro.produtosSemImagem(anyInt(), anyInt())).thenReturn(new PageResponse<>(
                List.of(new ProdutoCadastro(11L, "Refrigerante Cola 2L", "REFRI COLA 2L", "7891000100103", "RC2", "Cactus Cola", "UN", "Bebidas", "Refrigerantes")),
                0, 50, 1, 1, true, true));
        when(openFoodFacts.buscar(any())).thenReturn(List.of(new CandidataImagem("OPEN_FOOD_FACTS", "CC-BY-SA 3.0 (Open Food Facts)",
                "https://images.example.org/cola.jpg", "Cola 2L", "Cactus Cola", "https://world.openfoodfacts.org/product/7891000100103", true)));
        when(baixador.baixar(any())).thenReturn(Optional.of(foto()));
        when(cadastro.enviarFoto(any())).thenReturn("http://cadastro/api/v1/imagens-produto/abc.jpg");
    }

    private static byte[] foto() throws Exception {
        BufferedImage img = new BufferedImage(500, 500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 500, 500);
        g.setColor(new Color(180, 20, 20));
        g.fillRect(180, 60, 140, 380);
        g.dispose();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageIO.write(img, "png", saida);
        return saida.toByteArray();
    }

    private void ligarIaEAgente(long empresaId, String politica, String confiancaMinima) throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":null}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/IMAGENS_PRODUTO/config").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"" + politica + "\",\"confiancaMinima\":" + confiancaMinima + "}")).andExpect(status().isOk());
    }

    private void rodar(long empresaId) {
        var aberta = execucao.preparar(empresaId, AgenteImagensProduto.CODIGO, OrigemExecucao.MANUAL);
        execucao.processar(aberta.getId());
    }

    @Test
    void empresaNasceComIaDesligadaEExecucaoERecusada() throws Exception {
        mvc.perform(get("/api/v1/agentes/empresa").with(admin(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.iaHabilitada").value(false));
        mvc.perform(post("/api/v1/agentes/IMAGENS_PRODUTO/executar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AGENTES_IA_DESABILITADA"));
        verify(cadastro, never()).produtosSemImagem(anyInt(), anyInt());
    }

    @Test
    void iaLigadaMasAgenteDesligadoTambemERecusado() throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/agentes/IMAGENS_PRODUTO/executar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AGENTES_AGENTE_DESLIGADO"));
    }

    @Test
    void padraoRevisaoGeraPropostaPendenteSemMexerNoCadastro() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);

        verify(cadastro, never()).anexarImagem(anyLong(), any(), any());
        mvc.perform(get("/api/v1/agentes/propostas").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].situacao").value("PENDENTE"))
                .andExpect(jsonPath("$.conteudo[0].referenciaId").value(11))
                .andExpect(jsonPath("$.conteudo[0].temAnexo").value(true))
                .andExpect(jsonPath("$.conteudo[0].confianca").value(0.95));
        var exec = execucoes.findByEmpresaIdOrderByInicioDesc(1L, org.springframework.data.domain.Pageable.ofSize(5)).getContent().get(0);
        assertThat(exec.getSituacao()).isEqualTo(SituacaoExecucao.CONCLUIDA);
        assertThat(exec.getPropostasGeradas()).isEqualTo(1);
        assertThat(exec.getTokensEntrada()).isEqualTo(100);
        assertThat(exec.getTokensSaida()).isEqualTo(20);
    }

    @Test
    void aprovarPublicaPeloCadastroEDesfazerRemove() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);

        // pré-visualização da foto tratada
        mvc.perform(get("/api/v1/agentes/propostas/{id}/anexo", id).with(admin(1))).andExpect(status().isOk());

        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("APLICADA"))
                .andExpect(jsonPath("$.decididoPor").value("gerente.ana"));
        verify(cadastro).enviarFoto(any());
        verify(cadastro).anexarImagem(eq(11L), eq("http://cadastro/api/v1/imagens-produto/abc.jpg"), any());

        mvc.perform(post("/api/v1/agentes/propostas/{id}/reverter", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"foto ruim\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("REVERTIDA"));
        verify(cadastro).removerImagem(11L, "http://cadastro/api/v1/imagens-produto/abc.jpg");
    }

    @Test
    void falhaNoCadastroViraFalhouEPodeSerTentadaDeNovo() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);
        when(cadastro.enviarFoto(any())).thenThrow(new IllegalStateException("cadastro fora do ar"));

        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("FALHOU"))
                .andExpect(jsonPath("$.motivo").value(org.hamcrest.Matchers.containsString("cadastro fora do ar")));

        org.mockito.Mockito.doReturn("http://cadastro/api/v1/imagens-produto/def.jpg").when(cadastro).enviarFoto(any());
        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(admin(1)))
                .andExpect(jsonPath("$.situacao").value("APLICADA"));
    }

    @Test
    void rejeitadaNaoVoltaASerProposta() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);
        mvc.perform(post("/api/v1/agentes/propostas/{id}/rejeitar", id).with(admin(1)).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"outro sabor\"}"))
                .andExpect(jsonPath("$.situacao").value("REJEITADA"));

        rodar(1); // a mesma fila, o mesmo produto sem foto: o agente não insiste
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM agente_proposta", Integer.class)).isEqualTo(1);
    }

    @Test
    void politicaAutoAplicaSoComConfiancaSuficiente() throws Exception {
        ligarIaEAgente(1, "AUTO", "0.90");
        rodar(1);
        verify(cadastro).anexarImagem(eq(11L), any(), any());
        mvc.perform(get("/api/v1/agentes/propostas").with(admin(1)))
                .andExpect(jsonPath("$.conteudo[0].situacao").value("APLICADA"))
                .andExpect(jsonPath("$.conteudo[0].decididoPor").value("sistema (automático)"));
    }

    @Test
    void politicaAutoComConfiancaAbaixoDoMinimoCaiNaFila() throws Exception {
        respostaVisao.set("{\"corresponde\": true, \"confianca\": 0.70, \"problemas\": [], \"motivo\": \"parece\"}");
        ligarIaEAgente(1, "AUTO", "0.90");
        rodar(1);
        verify(cadastro, never()).anexarImagem(anyLong(), any(), any());
        mvc.perform(get("/api/v1/agentes/propostas").with(admin(1)))
                .andExpect(jsonPath("$.conteudo[0].situacao").value("PENDENTE"));
    }

    @Test
    void modeloQueDizQueNaoECorrespondenteNaoGeraProposta() throws Exception {
        respostaVisao.set("{\"corresponde\": false, \"confianca\": 0.9, \"problemas\": [\"marca_diferente\"], \"motivo\": \"outra marca\"}");
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM agente_proposta", Integer.class)).isZero();
    }

    @Test
    void semModeloDeVisaoNaoPropoeNada() throws Exception {
        ModeloLinguagem quebrado = new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) { throw new IllegalStateException("sem ollama"); }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new IllegalStateException("sem ollama"); }
        };
        when(roteador.para(any(), any())).thenReturn(quebrado);
        ligarIaEAgente(1, "AUTO", "0.10");
        rodar(1);
        verify(cadastro, never()).anexarImagem(anyLong(), any(), any());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM agente_proposta", Integer.class)).isZero();
    }

    @Test
    void limiteMensalDeTokensBloqueiaANovaExecucao() throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":100}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/IMAGENS_PRODUTO/config").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"REVISAO\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());
        rodar(1); // gasta 120 tokens (100 + 20): passa do limite

        mvc.perform(post("/api/v1/agentes/IMAGENS_PRODUTO/executar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AGENTES_LIMITE_MENSAL_ATINGIDO"));
        mvc.perform(get("/api/v1/agentes/empresa").with(admin(1)))
                .andExpect(jsonPath("$.tokensNoMes").value(120));
    }

    @Test
    void empresaNaoVeNemDecidePropostaDeOutra() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);

        mvc.perform(get("/api/v1/agentes/propostas").with(admin(2))).andExpect(jsonPath("$.conteudo.length()").value(0));
        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(admin(2))).andExpect(status().isNotFound());
        verify(cadastro, never()).anexarImagem(anyLong(), any(), any());
    }

    @Test
    void permissoesSeparamConsultarDecidirEGerenciar() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);

        mvc.perform(get("/api/v1/agentes/propostas").with(usuario(1, "AGENTES_CONSULTAR"))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(usuario(1, "AGENTES_CONSULTAR"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/agentes/empresa").with(usuario(1, "AGENTES_DECIDIR", "AGENTES_CONSULTAR")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":false,\"perfilPadrao\":\"LOCAL\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/agentes/propostas").with(usuario(1))).andExpect(status().isForbidden());
    }

    @Test
    void listaOsAgentesComContagemDePropostas() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        rodar(1);
        mvc.perform(get("/api/v1/agentes").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo=='IMAGENS_PRODUTO')].pendentes").value(1))
                .andExpect(jsonPath("$[?(@.codigo=='IMAGENS_PRODUTO')].ativo").value(true));
    }

    @Test
    void perguntaAoErpExigeIaHabilitadaNaEmpresa() throws Exception {
        mvc.perform(post("/api/v1/agentes/perguntar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pergunta\":\"quanto vendi hoje?\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AGENTES_IA_DESABILITADA"));
    }

    @Test
    void perguntaAoErpRespondeEContaTokensDaEmpresa() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        mvc.perform(post("/api/v1/agentes/perguntar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pergunta\":\"quanto vendi hoje?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resposta").value("Você vendeu R$ 100,00."))
                .andExpect(jsonPath("$.tokensEntrada").value(300));
        Long tokens = jdbc.queryForObject(
                "SELECT tokens_entrada + tokens_saida FROM agente_execucao WHERE agente = 'PERGUNTE_ERP' AND empresa_id = 1", Long.class);
        assertThat(tokens).isEqualTo(340L);
    }

    @Test
    void perguntaEmBrancoOuSemPermissaoNaoChegaAoModelo() throws Exception {
        ligarIaEAgente(1, "REVISAO", "0.85");
        mvc.perform(post("/api/v1/agentes/perguntar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pergunta\":\"  \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/agentes/perguntar").with(usuario(1, "CADASTRO_PRODUTO_CONSULTAR")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pergunta\":\"oi\"}")).andExpect(status().isForbidden());
    }

    @Test
    void agenteDeAnomaliasAvisaDiaSemVendaSoInformaENaoRepeteOAviso() throws Exception {
        java.time.LocalDate ontem = java.time.LocalDate.now().minusDays(1);
        java.util.List<br.com.cactusdigital.erp.agentes.anomalia.BiClient.Dia> dias = new java.util.ArrayList<>();
        for (int i = 0; i < 37; i++) {
            java.time.LocalDate d = ontem.minusDays(i);
            double valor = i == 2 ? 0 : 1000 + ((i % 3) - 1) * 50;
            dias.add(new br.com.cactusdigital.erp.agentes.anomalia.BiClient.Dia(d, java.math.BigDecimal.valueOf(valor)));
        }
        when(bi.faturamento(eq(1L), any(), any())).thenReturn(new br.com.cactusdigital.erp.agentes.anomalia.BiClient.Faturamento(dias));
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":null}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/ANOMALIAS_FATURAMENTO/config").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());

        for (int rodada = 0; rodada < 2; rodada++) {
            var aberta = execucao.preparar(1L, "ANOMALIAS_FATURAMENTO", OrigemExecucao.MANUAL);
            execucao.processar(aberta.getId());
        }

        mvc.perform(get("/api/v1/agentes/propostas").param("agente", "ANOMALIAS_FATURAMENTO").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].aplicavel").value(false))
                .andExpect(jsonPath("$.conteudo[0].titulo").value(org.hamcrest.Matchers.startsWith("Queda de faturamento")));
        long id = jdbc.queryForObject("SELECT id FROM agente_proposta", Long.class);
        mvc.perform(post("/api/v1/agentes/propostas/{id}/aprovar", id).with(admin(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AGENTES_PROPOSTA_NAO_APLICAVEL"));
    }

    @Test
    void agenteDeRiscoDeCaixaAvisaUmaVezPorSemanaEOAvisoENaoAplicavel() throws Exception {
        java.time.LocalDate hoje = java.time.LocalDate.now();
        when(financeiro.posicaoCaixa(1L)).thenReturn(new br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.PosicaoCaixa(new java.math.BigDecimal("1000")));
        when(financeiro.fluxoDiario(eq(1L), any(), any())).thenReturn(List.of(
                new br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.PeriodoFluxo(hoje.plusDays(3), null, null, new java.math.BigDecimal("-1500"), null)));
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":null}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/RISCO_CAIXA/config").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());

        for (int rodada = 0; rodada < 2; rodada++) {
            var aberta = execucao.preparar(1L, "RISCO_CAIXA", OrigemExecucao.MANUAL);
            execucao.processar(aberta.getId());
        }

        mvc.perform(get("/api/v1/agentes/propostas").param("agente", "RISCO_CAIXA").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].aplicavel").value(false))
                .andExpect(jsonPath("$.conteudo[0].titulo").value(org.hamcrest.Matchers.startsWith("Caixa pode faltar em")));
    }

    @Test
    void agenteDeCobrancaPriorizaClientesECobraOMesmoClienteSoUmaVezPorJanela() throws Exception {
        var titulo = new br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.TituloReceber(
                1L, 77L, "ABERTA", true, 20, new java.math.BigDecimal("350.00"), new java.math.BigDecimal("340.00"));
        when(financeiro.titulosReceber(eq(1L), anyInt(), anyInt())).thenReturn(
                new br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient.PaginaTitulos(List.of(titulo), true));
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":null}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/COBRANCA/config").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());

        when(cadastro.nomeCliente(77L)).thenReturn(Optional.of("Maria Souza"));
        for (int rodada = 0; rodada < 2; rodada++) {
            var aberta = execucao.preparar(1L, "COBRANCA", OrigemExecucao.MANUAL);
            execucao.processar(aberta.getId());
        }

        mvc.perform(get("/api/v1/agentes/propostas").param("agente", "COBRANCA").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].titulo").value(org.hamcrest.Matchers.startsWith("Cobrar Maria Souza")))
                .andExpect(jsonPath("$.conteudo[0].aplicavel").value(false));
    }

    @Test
    void agenteDeReposicaoJuntaTudoNumUnicoAvisoPorSemana() throws Exception {
        when(estoque.reposicao(1L)).thenReturn(List.of(
                new br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient.Sugestao(5L, "Arroz 5kg", new java.math.BigDecimal("12"),
                        new java.math.BigDecimal("6"), new java.math.BigDecimal("2"), new java.math.BigDecimal("180"), "ALTA"),
                new br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient.Sugestao(6L, "Feijão 1kg", new java.math.BigDecimal("40"),
                        new java.math.BigDecimal("5"), new java.math.BigDecimal("8"), new java.math.BigDecimal("110"), "MEDIA")));
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\",\"limiteMensalTokens\":null}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/REPOSICAO_ESTOQUE/config").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());

        for (int rodada = 0; rodada < 2; rodada++) {
            var aberta = execucao.preparar(1L, "REPOSICAO_ESTOQUE", OrigemExecucao.MANUAL);
            execucao.processar(aberta.getId());
        }

        mvc.perform(get("/api/v1/agentes/propostas").param("agente", "REPOSICAO_ESTOQUE").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].titulo").value("2 produto(s) para repor esta semana"))
                .andExpect(jsonPath("$.conteudo[0].descricao").value(org.hamcrest.Matchers.containsString("Arroz 5kg")));
    }
}
