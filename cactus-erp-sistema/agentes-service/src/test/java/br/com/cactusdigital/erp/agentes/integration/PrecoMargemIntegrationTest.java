package br.com.cactusdigital.erp.agentes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
import br.com.cactusdigital.erp.agentes.cliente.ProdutoPreco;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.preco.CadastroPrecoPorta;
import br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;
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
 * Agente de preço/margem ponta a ponta contra MySQL real (cadastro, estoque e modelo falsos): regras, comentário do
 * modelo com teto de tokens, aceitar altera o preço no cadastro com o token de quem aceitou, rejeitada não volta,
 * nunca altera sozinho, isolamento por empresa e permissões.
 */
@Testcontainers
@SpringBootTest(properties = {"cactus.agentes.preco.max-tokens-rodada=60", "cactus.agentes.preco.max-chamadas-modelo=5"})
class PrecoMargemIntegrationTest {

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

    @MockitoBean ModeloRouter roteador;
    @MockitoBean CadastroBaseClient cadastro;
    @MockitoBean EstoqueClient estoque;
    @MockitoBean CadastroPrecoPorta cadastroPreco;
    @MockitoBean br.com.cactusdigital.erp.agentes.preco.ProducaoPrecoPorta producao;
    @MockitoBean br.com.cactusdigital.erp.agentes.anomalia.BiClient bi;
    @MockitoBean br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient financeiroLeitura;
    @MockitoBean br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta financeiro;

    MockMvc mvc;
    final AtomicInteger chamadasModelo = new AtomicInteger();
    final AtomicReference<String> ultimoPrompt = new AtomicReference<>();

    private static RequestPostProcessor usuario(long empresaId, String... autoridades) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", 7L).claim("login", "gerente.ana"))
                .authorities(Arrays.stream(autoridades).map(SimpleGrantedAuthority::new).toArray(GrantedAuthority[]::new));
    }

    private static RequestPostProcessor admin(long empresaId) {
        return usuario(empresaId, "AGENTES_CONSULTAR", "AGENTES_DECIDIR", "AGENTES_GERENCIAR", "CADASTRO_PRODUTO_EDITAR");
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        for (String tabela : List.of("preco_sugestao", "conciliacao_sugestao", "agente_proposta_anexo", "agente_proposta", "agente_execucao",
                "agente_config", "agente_empresa")) {
            jdbc.update("DELETE FROM " + tabela);
        }
        reset(cadastro, estoque, cadastroPreco, roteador);
        chamadasModelo.set(0);
        ModeloLinguagem modelo = new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) {
                chamadasModelo.incrementAndGet();
                ultimoPrompt.set(u);
                return new RespostaModelo("Avise a equipe do caixa sobre o novo preço.", 40, 10);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
        when(roteador.para(any(), any())).thenReturn(modelo);
        when(estoque.parados(anyLong(), anyInt(), anyInt())).thenReturn(List.of());
    }

    private void ligar(long empresaId) throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\"}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/PRECO_MARGEM/config").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());
    }

    private static ProdutoPreco produto(long id, String nome, String custo, String compra, String venda) {
        return new ProdutoPreco(id, nome, custo == null ? null : new BigDecimal(custo), compra == null ? null : new BigDecimal(compra),
                venda == null ? null : new BigDecimal(venda));
    }

    private void catalogo(ProdutoPreco... produtos) {
        when(cadastro.produtosAtivos(anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(produtos), 0, 200, produtos.length, 1, true, true));
    }

    private void gerar(long empresaId) throws Exception {
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(empresaId))).andExpect(status().isOk());
    }

    @Test
    void sugerePeloPrecoDaFichaSemAlterarEARodadaDoCadastroNaoApaga() throws Exception {
        ligar(1);
        when(producao.alertas(3L)).thenReturn(new br.com.cactusdigital.erp.agentes.preco.ProducaoPrecoPorta.Alertas(2, 0, false,
                List.of(new br.com.cactusdigital.erp.agentes.preco.ProducaoPrecoPorta.Item(9L, "Bolo", 1L, new BigDecimal("8.00"),
                        new BigDecimal("10.00"), new BigDecimal("14.90"), new BigDecimal("5.00"), new BigDecimal("20.00")))));
        catalogo(produto(1, "Bolo", "8.00", null, "8.50"));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar-por-ficha?perfilId=3").with(admin(1)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar-por-ficha?perfilId=3")
                        .with(usuario(1, "AGENTES_GERENCIAR", "PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sugestoesGeradas").value(1))
                .andExpect(jsonPath("$.sugestoes[0].tipo").value("MARGEM_FICHA"))
                .andExpect(jsonPath("$.sugestoes[0].precoSugerido").value(14.90));
        gerar(1);
        mvc.perform(get("/api/v1/agentes/preco/sugestoes").with(admin(1)))
                .andExpect(jsonPath("$.totalRegistros").value(1))
                .andExpect(jsonPath("$.conteudo[0].tipo").value("MARGEM_FICHA"));
        verify(cadastroPreco, never()).atualizarPrecoVenda(any(), any());
    }

    @Test
    void iaDesligadaRecusaAGeracao() throws Exception {
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_IA_DESABILITADA"));
        verify(cadastro, never()).produtosAtivos(anyInt(), anyInt());
    }

    @Test
    void geraReajusteEPromocaoSemAlterarPrecoNenhum() throws Exception {
        ligar(1);
        catalogo(produto(1, "Café 500g", "10.00", null, "11.00"), produto(2, "Leite", "6.00", "6.00", "12.00"),
                produto(3, "Sem custo", null, null, "9.00"), produto(4, "Saudável", "5.00", "5.00", "10.00"));
        when(estoque.parados(anyLong(), anyInt(), anyInt())).thenReturn(List.of(
                new EstoqueClient.Parado(2L, "Leite", new BigDecimal("40"), new BigDecimal("240.00"))));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.produtosAnalisados").value(4))
                .andExpect(jsonPath("$.produtosSemCustoOuPreco").value(1))
                .andExpect(jsonPath("$.sugestoesGeradas").value(2))
                .andExpect(jsonPath("$.sugestoes[0].produtoId").value(1))
                .andExpect(jsonPath("$.sugestoes[0].tipo").value("MARGEM_BAIXA"))
                .andExpect(jsonPath("$.sugestoes[0].precoSugerido").value(13.9))
                .andExpect(jsonPath("$.sugestoes[0].situacao").value("PROPOSTA"))
                .andExpect(jsonPath("$.sugestoes[0].comentarioModelo").value("Avise a equipe do caixa sobre o novo preço."))
                .andExpect(jsonPath("$.sugestoes[1].produtoId").value(2))
                .andExpect(jsonPath("$.sugestoes[1].tipo").value("ESTOQUE_PARADO"))
                .andExpect(jsonPath("$.sugestoes[1].precoSugerido").value(10.9));

        verify(cadastroPreco, never()).atualizarPrecoVenda(anyLong(), any());
        assertThat(jdbc.queryForObject("SELECT situacao FROM agente_execucao WHERE agente='PRECO_MARGEM'", String.class)).isEqualTo("CONCLUIDA");
    }

    @Test
    void promptDoModeloNaoLevaNomeNemValores() throws Exception {
        ligar(1);
        catalogo(produto(1, "Café Melitta 500g", "10.00", null, "11.00"));

        gerar(1);

        assertThat(chamadasModelo.get()).isEqualTo(1);
        assertThat(ultimoPrompt.get()).doesNotContain("Melitta", "Café", "10.00", "11.00", "R$");
    }

    @Test
    void tetoDeTokensDaRodadaLimitaOsComentarios() throws Exception {
        ligar(1);
        catalogo(produto(1, "A", "10.00", null, "11.00"), produto(2, "B", "10.00", null, "11.00"), produto(3, "C", "10.00", null, "11.00"));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoesGeradas").value(3)).andExpect(jsonPath("$.comentariosModelo").value(2));

        assertThat(chamadasModelo.get()).isEqualTo(2); // teto 60 tokens: cada chamada gasta 50; a 3ª não acontece
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM preco_sugestao WHERE comentario_modelo IS NULL", Integer.class)).isEqualTo(1);
    }

    @Test
    void semModeloAindaSugerePelasRegras() throws Exception {
        ligar(1);
        when(roteador.para(any(), any())).thenThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode.MODELO_INDISPONIVEL));
        catalogo(produto(1, "A", "10.00", null, "11.00"));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoesGeradas").value(1))
                .andExpect(jsonPath("$.sugestoes[0].comentarioModelo").doesNotExist());
    }

    @Test
    void estoqueForaDoArSegueSemPromocoes() throws Exception {
        ligar(1);
        when(estoque.parados(anyLong(), anyInt(), anyInt())).thenThrow(new IllegalStateException("estoque fora do ar"));
        catalogo(produto(1, "A", "10.00", null, "11.00"), produto(2, "B", "6.00", "6.00", "12.00"));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoesGeradas").value(1)).andExpect(jsonPath("$.sugestoes[0].produtoId").value(1));
    }

    @Test
    void aceitarAlteraOPrecoNoCadastroERejeitarNao() throws Exception {
        ligar(1);
        catalogo(produto(1, "A", "10.00", null, "11.00"), produto(2, "B", "10.00", null, "11.00"));
        gerar(1);
        long idAceita = jdbc.queryForObject("SELECT id FROM preco_sugestao WHERE produto_id=1", Long.class);
        long idRejeitada = jdbc.queryForObject("SELECT id FROM preco_sugestao WHERE produto_id=2", Long.class);

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + idAceita + "/aceitar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ACEITA")).andExpect(jsonPath("$.decididoPor").value("gerente.ana"));
        verify(cadastroPreco).atualizarPrecoVenda(1L, new BigDecimal("13.900000"));

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + idRejeitada + "/rejeitar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"concorrente está mais barato\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("REJEITADA")).andExpect(jsonPath("$.motivo").value("concorrente está mais barato"));
        verify(cadastroPreco, never()).atualizarPrecoVenda(org.mockito.ArgumentMatchers.eq(2L), any());

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + idAceita + "/aceitar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_SUGESTAO_SITUACAO_INVALIDA"));
    }

    @Test
    void cadastroRecusarDeixaAPropostaComOErro() throws Exception {
        ligar(1);
        catalogo(produto(1, "A", "10.00", null, "11.00"));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM preco_sugestao", Long.class);
        doThrow(new IllegalStateException("produto inativo")).when(cadastroPreco).atualizarPrecoVenda(anyLong(), any());

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + id + "/aceitar").with(admin(1))).andExpect(status().isBadGateway());

        mvc.perform(get("/api/v1/agentes/preco/sugestoes/" + id).with(admin(1)))
                .andExpect(jsonPath("$.situacao").value("PROPOSTA")).andExpect(jsonPath("$.erroAplicacao").value(org.hamcrest.Matchers.containsString("produto inativo")));
    }

    @Test
    void novaRodadaRecalculaAsAbertasENaoRepropoeAsRejeitadas() throws Exception {
        ligar(1);
        catalogo(produto(1, "A", "10.00", null, "11.00"), produto(2, "B", "10.00", null, "11.00"));
        gerar(1);
        long rejeitada = jdbc.queryForObject("SELECT id FROM preco_sugestao WHERE produto_id=2", Long.class);
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + rejeitada + "/rejeitar").with(admin(1))).andExpect(status().isOk());

        gerar(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM preco_sugestao WHERE situacao='PROPOSTA'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM preco_sugestao WHERE situacao='REJEITADA'", Integer.class)).isEqualTo(1);
        mvc.perform(get("/api/v1/agentes/preco/sugestoes?situacao=PROPOSTA&tipo=MARGEM_BAIXA").with(admin(1)))
                .andExpect(jsonPath("$.conteudo.length()").value(1)).andExpect(jsonPath("$.conteudo[0].produtoId").value(1));
    }

    @Test
    void sugestaoDeUmaEmpresaNaoApareceNemSeDecideParaOutra() throws Exception {
        ligar(1);
        ligar(2);
        catalogo(produto(1, "A", "10.00", null, "11.00"));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM preco_sugestao", Long.class);

        mvc.perform(get("/api/v1/agentes/preco/sugestoes").with(admin(2))).andExpect(jsonPath("$.conteudo.length()").value(0));
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + id + "/aceitar").with(admin(2))).andExpect(status().isNotFound());
        verify(cadastroPreco, never()).atualizarPrecoVenda(anyLong(), any());
    }

    @Test
    void aceitarExigePermissaoDeEditarProdutoEGerarExigeGerenciar() throws Exception {
        ligar(1);
        catalogo(produto(1, "A", "10.00", null, "11.00"));
        gerar(1);
        long id = jdbc.queryForObject("SELECT id FROM preco_sugestao", Long.class);

        mvc.perform(post("/api/v1/agentes/preco/sugestoes/" + id + "/aceitar").with(usuario(1, "AGENTES_DECIDIR", "AGENTES_CONSULTAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/agentes/preco/sugestoes/gerar").with(usuario(1, "AGENTES_CONSULTAR"))).andExpect(status().isForbidden());
        verify(cadastroPreco, never()).atualizarPrecoVenda(anyLong(), any());
    }
}
