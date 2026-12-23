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
import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.qualidade.CadastroQualidadePorta;
import br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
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
 * Agente de qualidade de cadastro ponta a ponta contra MySQL real (cadastro e modelo falsos): regras, modelo só onde a
 * regra não resolve e com teto de tokens, sem dado de identificação no prompt, aceitar corrige o campo certo com o
 * token de quem aceitou, duplicados só sinalizados (nunca mesclados), rejeitada não volta, isolamento por empresa e
 * permissões.
 */
@Testcontainers
@SpringBootTest(properties = {"cactus.agentes.qualidade.max-tokens-rodada=60", "cactus.agentes.qualidade.max-chamadas-modelo=5"})
class QualidadeCadastroIntegrationTest {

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
    @MockitoBean CadastroQualidadePorta cadastroQualidade;
    @MockitoBean br.com.cactusdigital.erp.agentes.preco.CadastroPrecoPorta cadastroPreco;
    @MockitoBean br.com.cactusdigital.erp.agentes.anomalia.BiClient bi;
    @MockitoBean br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient financeiroLeitura;
    @MockitoBean br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta financeiro;

    MockMvc mvc;
    final List<String> prompts = new CopyOnWriteArrayList<>();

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
        for (String tabela : List.of("qualidade_sugestao", "preco_sugestao", "conciliacao_sugestao", "agente_proposta_anexo", "agente_proposta",
                "agente_execucao", "agente_config", "agente_empresa")) {
            jdbc.update("DELETE FROM " + tabela);
        }
        reset(cadastro, estoque, cadastroQualidade, roteador);
        prompts.clear();
        // O modelo escolhe sempre a opção 1; e, para descrição, devolve uma versão legível.
        ModeloLinguagem modelo = new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) {
                prompts.add(u);
                return u.startsWith("Descrição: ") ? new RespostaModelo("Presunto Fatiado 200g", 30, 5) : new RespostaModelo("1", 30, 5);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
        when(roteador.para(any(), any())).thenReturn(modelo);
        when(cadastro.unidades()).thenReturn(List.of(new ReferenciaCadastro(1L, null, "UN", null), new ReferenciaCadastro(2L, null, "KG", null)));
        when(cadastro.marcas()).thenReturn(List.of(new ReferenciaCadastro(10L, "Melitta", null, null)));
        when(cadastro.subgrupos()).thenReturn(List.of(new ReferenciaCadastro(20L, "Bebidas", null, null), new ReferenciaCadastro(21L, "Mercearia", null, null)));
        when(cadastro.ncmPorCodigo(any())).thenAnswer(i -> "08039000".equals(i.getArgument(0))
                ? Optional.of(new ReferenciaCadastro(55L, null, null, "08039000")) : Optional.empty());
    }

    private void ligar(long empresaId) throws Exception {
        mvc.perform(put("/api/v1/agentes/empresa").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"iaHabilitada\":true,\"perfilPadrao\":\"LOCAL\"}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/agentes/QUALIDADE_CADASTRO/config").with(admin(empresaId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ativo\":true,\"politica\":\"SOMENTE_SUGERIR\",\"confiancaMinima\":0.85}")).andExpect(status().isOk());
    }

    private static ProdutoQualidade produto(long id, String nome, String gtin, String ncm, String unidade, Long marcaId, String marca, Long subgrupoId, String subgrupo) {
        return new ProdutoQualidade(id, nome, gtin, "INT-" + id, ncm, unidade == null ? null : "UN".equals(unidade) ? 1L : 2L, unidade,
                marcaId, marca, subgrupoId, subgrupo, null);
    }

    private void catalogo(ProdutoQualidade... produtos) {
        when(cadastro.produtosParaQualidade(anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(produtos), 0, 200, produtos.length, 1, true, true));
    }

    /** Sete problemas em cinco produtos: descrição (1), NCM+unidade (2), GTIN+categoria (3) e um par de duplicados (4 e 5). */
    private void catalogoDeExemplo() {
        catalogo(
                produto(1, "CAFE MELITTA 500G", "7891000100103", "09012100", "UN", 10L, "Melitta", 20L, "Bebidas"),
                produto(2, "Banana Prata Kg", null, "0803.90.00", "UN", 10L, "Melitta", 20L, "Bebidas"),
                produto(3, "Produto Sem Classe", "7891000100104", "09012100", "UN", 10L, "Melitta", null, null),
                produto(4, "Leite Integral 1L", null, "04012010", "UN", 10L, "Melitta", 20L, "Bebidas"),
                produto(5, "Leite Integral 1L", null, "04012010", "UN", 10L, "Melitta", 20L, "Bebidas"));
    }

    private void gerar(long empresaId) throws Exception {
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(empresaId))).andExpect(status().isOk());
    }

    private long idDe(String tipo, long produtoId) {
        return jdbc.queryForObject("SELECT id FROM qualidade_sugestao WHERE tipo=? AND produto_id=?", Long.class, tipo, produtoId);
    }

    @Test
    void iaDesligadaRecusaAGeracao() throws Exception {
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_IA_DESABILITADA"));
        verify(cadastro, never()).produtosParaQualidade(anyInt(), anyInt());
    }

    @Test
    void geraSugestoesPorRegraSemCorrigirNadaSozinho() throws Exception {
        ligar(1);
        catalogoDeExemplo();

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.produtosAnalisados").value(5))
                .andExpect(jsonPath("$.sugestoesGeradas").value(7))
                .andExpect(jsonPath("$.sugestoes[0].tipo").value("NCM_INVALIDO"))
                .andExpect(jsonPath("$.sugestoes[0].valorSugerido").value("08039000"))
                .andExpect(jsonPath("$.sugestoes[0].origem").value("REGRA"))
                .andExpect(jsonPath("$.sugestoes[0].aplicavel").value(true))
                .andExpect(jsonPath("$.sugestoes[0].situacao").value("PROPOSTA"));

        verify(cadastroQualidade, never()).corrigir(anyLong(), any());
        assertThat(jdbc.queryForObject("SELECT situacao FROM agente_execucao WHERE agente='QUALIDADE_CADASTRO'", String.class)).isEqualTo("CONCLUIDA");
        assertThat(jdbc.queryForObject("SELECT valor_sugerido FROM qualidade_sugestao WHERE tipo='DESCRICAO_FORA_PADRAO'", String.class)).isEqualTo("Cafe Melitta 500g");
        assertThat(jdbc.queryForObject("SELECT valor_sugerido FROM qualidade_sugestao WHERE tipo='UNIDADE_INCOERENTE'", String.class)).isEqualTo("KG");
        assertThat(jdbc.queryForObject("SELECT valor_sugerido FROM qualidade_sugestao WHERE tipo='SEM_CATEGORIA'", String.class)).isEqualTo("Bebidas");
        assertThat(jdbc.queryForObject("SELECT origem FROM qualidade_sugestao WHERE tipo='SEM_CATEGORIA'", String.class)).isEqualTo("MODELO");
        // GTIN com dígito errado e duplicados não têm correção automática.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM qualidade_sugestao WHERE valor_sugerido IS NULL", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT relacionados FROM qualidade_sugestao WHERE tipo='DUPLICADO_PROVAVEL' AND produto_id=4", String.class)).isEqualTo("5");
    }

    @Test
    void ncmForaDaTabelaSoSinaliza() throws Exception {
        ligar(1);
        catalogo(produto(1, "Café Melitta 500g", null, "9999.99.99", "UN", 10L, "Melitta", 20L, "Bebidas"));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoesGeradas").value(1))
                .andExpect(jsonPath("$.sugestoes[0].aplicavel").value(false))
                .andExpect(jsonPath("$.sugestoes[0].justificativa").value(org.hamcrest.Matchers.containsString("não consta na tabela de NCM")));
    }

    @Test
    void promptDoModeloNaoLevaGtinCodigoInternoNemIds() throws Exception {
        ligar(1);
        catalogo(produto(3, "Produto Sem Classe", "7891000100103", "09012100", "UN", 10L, "Melitta", null, null));

        gerar(1);

        assertThat(prompts).hasSize(1);
        assertThat(prompts.get(0)).contains("Produto Sem Classe", "1. Bebidas");
        assertThat(prompts.get(0)).doesNotContain("7891000100103", "INT-3", "empresa", "gerente.ana");
    }

    @Test
    void tetoDeTokensDaRodadaLimitaAsChamadasAoModelo() throws Exception {
        ligar(1);
        catalogo(produto(1, "Produto A", null, "09012100", "UN", 10L, "Melitta", null, null),
                produto(2, "Produto B", null, "09012100", "UN", 10L, "Melitta", null, null),
                produto(3, "Produto C", null, "09012100", "UN", 10L, "Melitta", null, null));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resolvidasPeloModelo").value(2)).andExpect(jsonPath("$.sugestoesGeradas").value(2));

        assertThat(prompts).hasSize(2); // teto 60 tokens: cada chamada gasta 35; a 3ª não acontece e o produto C fica sem sugestão
    }

    @Test
    void semModeloSugerePelasRegrasEIgnoraOQueDependiaDele() throws Exception {
        ligar(1);
        when(roteador.para(any(), any())).thenThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode.MODELO_INDISPONIVEL));
        catalogoDeExemplo();

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sugestoesGeradas").value(6)).andExpect(jsonPath("$.resolvidasPeloModelo").value(0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM qualidade_sugestao WHERE tipo='SEM_CATEGORIA'", Integer.class)).isZero();
    }

    @Test
    void aceitarCorrigeSoOCampoDaSugestaoComOTokenDoUsuario() throws Exception {
        ligar(1);
        catalogoDeExemplo();
        gerar(1);

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("NCM_INVALIDO", 2) + "/aceitar").with(admin(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ACEITA")).andExpect(jsonPath("$.decididoPor").value("gerente.ana"));
        verify(cadastroQualidade).corrigir(2L, new CadastroQualidadePorta.Correcao(55L, null, null, null, null, null));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("UNIDADE_INCOERENTE", 2) + "/aceitar").with(admin(1))).andExpect(status().isOk());
        verify(cadastroQualidade).corrigir(2L, new CadastroQualidadePorta.Correcao(null, null, null, 2L, null, null));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("DESCRICAO_FORA_PADRAO", 1) + "/aceitar").with(admin(1))).andExpect(status().isOk());
        verify(cadastroQualidade).corrigir(1L, new CadastroQualidadePorta.Correcao(null, null, "Cafe Melitta 500g", null, null, null));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("SEM_CATEGORIA", 3) + "/aceitar").with(admin(1))).andExpect(status().isOk());
        verify(cadastroQualidade).corrigir(3L, new CadastroQualidadePorta.Correcao(null, null, null, null, null, 20L));

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("NCM_INVALIDO", 2) + "/aceitar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_SUGESTAO_SITUACAO_INVALIDA"));
    }

    @Test
    void duplicadoNuncaEMescladoSoSePodeDispensar() throws Exception {
        ligar(1);
        catalogoDeExemplo();
        gerar(1);
        long duplicado = idDe("DUPLICADO_PROVAVEL", 4);

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + duplicado + "/aceitar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("AGENTES_QUALIDADE_SEM_CORRECAO"));
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("GTIN_INVALIDO", 3) + "/aceitar").with(admin(1)))
                .andExpect(status().isUnprocessableEntity());
        verify(cadastroQualidade, never()).corrigir(anyLong(), any());

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + duplicado + "/rejeitar").with(admin(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"são dois depósitos diferentes\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("REJEITADA")).andExpect(jsonPath("$.motivo").value("são dois depósitos diferentes"));
        verify(cadastroQualidade, never()).corrigir(anyLong(), any());
    }

    @Test
    void cadastroRecusarDeixaAPropostaComOErro() throws Exception {
        ligar(1);
        catalogoDeExemplo();
        gerar(1);
        long id = idDe("NCM_INVALIDO", 2);
        doThrow(new IllegalStateException("NCM inexistente")).when(cadastroQualidade).corrigir(anyLong(), any());

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + id + "/aceitar").with(admin(1))).andExpect(status().isBadGateway());

        mvc.perform(get("/api/v1/agentes/qualidade-cadastro/sugestoes/" + id).with(admin(1)))
                .andExpect(jsonPath("$.situacao").value("PROPOSTA")).andExpect(jsonPath("$.erroAplicacao").value(org.hamcrest.Matchers.containsString("NCM inexistente")));
    }

    @Test
    void novaRodadaRecalculaAsAbertasENaoRepropoeAsRejeitadas() throws Exception {
        ligar(1);
        catalogoDeExemplo();
        gerar(1);
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("DESCRICAO_FORA_PADRAO", 1) + "/rejeitar").with(admin(1))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + idDe("SEM_CATEGORIA", 3) + "/rejeitar").with(admin(1))).andExpect(status().isOk());
        int chamadasAntes = prompts.size();

        gerar(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM qualidade_sugestao WHERE situacao='PROPOSTA'", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM qualidade_sugestao WHERE situacao='REJEITADA'", Integer.class)).isEqualTo(2);
        assertThat(prompts).hasSize(chamadasAntes); // a categoria rejeitada não gasta modelo de novo
        mvc.perform(get("/api/v1/agentes/qualidade-cadastro/sugestoes?situacao=PROPOSTA&tipo=NCM_INVALIDO").with(admin(1)))
                .andExpect(jsonPath("$.conteudo.length()").value(1)).andExpect(jsonPath("$.conteudo[0].produtoId").value(2));
    }

    @Test
    void sugestaoDeUmaEmpresaNaoApareceNemSeDecideParaOutra() throws Exception {
        ligar(1);
        ligar(2);
        catalogoDeExemplo();
        gerar(1);
        long id = idDe("NCM_INVALIDO", 2);

        mvc.perform(get("/api/v1/agentes/qualidade-cadastro/sugestoes").with(admin(2))).andExpect(jsonPath("$.conteudo.length()").value(0));
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + id + "/aceitar").with(admin(2))).andExpect(status().isNotFound());
        verify(cadastroQualidade, never()).corrigir(anyLong(), any());
    }

    @Test
    void aceitarExigePermissaoDeEditarProdutoEGerarExigeGerenciar() throws Exception {
        ligar(1);
        catalogoDeExemplo();
        gerar(1);
        long id = idDe("NCM_INVALIDO", 2);

        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/" + id + "/aceitar").with(usuario(1, "AGENTES_DECIDIR", "AGENTES_CONSULTAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/agentes/qualidade-cadastro/sugestoes/gerar").with(usuario(1, "AGENTES_CONSULTAR"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/agentes/qualidade-cadastro/sugestoes").with(usuario(1))).andExpect(status().isForbidden());
        verify(cadastroQualidade, never()).corrigir(anyLong(), any());
    }
}
