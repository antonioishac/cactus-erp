package br.com.cactusdigital.erp.producao.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class FichaTecnicaIntegrationTest extends BaseIntegrationTest {
    @org.springframework.beans.factory.annotation.Autowired
    br.com.cactusdigital.erp.producao.service.PublicadorComposicao publicador;
    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;


    @MockitoBean ProdutoCatalogo catalogo;
    @MockitoBean br.com.cactusdigital.erp.producao.client.EstoqueMovimentos estoque;

    @BeforeEach
    void catalogoFalso() {
        // produtos 100+ são insumos em KG; os demais, unidades
        when(catalogo.buscar(anyLong())).thenAnswer(c -> {
            long id = c.getArgument(0);
            return new ProdutoInfo(id, "P" + id, "Produto " + id, id >= 100 ? "KG" : "UN", null, null, null);
        });
    }

    private static String ficha(long empresa, long produto, long insumo, String unidade) {
        return """
                {"empresaId":%d,"produtoId":%d,"descricao":"Receita %d","tipo":"PRODUCAO","rendimento":10,
                 "itens":[{"produtoId":%d,"quantidade":500,"unidade":"%s","perdaPercentual":20}]}
                """.formatted(empresa, produto, produto, insumo, unidade);
    }

    private String criar(String corpo) throws Exception {
        return mvc.perform(post("/api/v1/fichas").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private static long id(String json) {
        return Long.parseLong(json.replaceFirst("(?s)^\\{\"id\":(\\d+).*", "$1"));
    }

    @Test
    void ondeEUsadoSobeOsNiveisComPerdaESoNaEmpresa() throws Exception {
        criar(ficha(1, 30, 150, "KG"));
        criar(ficha(1, 131, 30, "UN"));
        // 500 KG com 20% de perda e rendimento 10 = 62,5 por unidade; o nível de cima multiplica por 62,5 de novo
        mvc.perform(get("/api/v1/fichas/onde-usado?empresaId=1&produtoId=150").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].produtoId").value(30))
                .andExpect(jsonPath("$[0].consumoPorUnidade").value(62.5))
                .andExpect(jsonPath("$[1].direto").value(false))
                .andExpect(jsonPath("$[1].consumoPorUnidade").value(3906.25));
        mvc.perform(get("/api/v1/fichas/onde-usado?empresaId=2&produtoId=150").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void criaConvertendoUnidadeVersionaEAtualiza() throws Exception {
        String criada = criar(ficha(1, 1, 100, "G"));
        assertThat(criada).contains("\"versao\":1", "\"unidade\":\"UN\"", "\"fatorConversao\":0.001");
        long fichaId = id(criada);

        mvc.perform(post("/api/v1/fichas/" + fichaId + "/nova-versao").with(com("PRODUCAO_GERENCIAR")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.versao").value(2));
        mvc.perform(put("/api/v1/fichas/" + fichaId).with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(ficha(1, 1, 101, "KG")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens[0].produtoId").value(101));
        mvc.perform(get("/api/v1/fichas").param("empresaId", "1").param("produtoId", "1").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalRegistros").value(2));
    }

    @Test
    void recusaCicloDiretoEIndiretoEUnidadeSemConversao() throws Exception {
        criar(ficha(2, 1, 2, "UN"));
        criar(ficha(2, 2, 3, "UN"));
        for (String corpo : new String[] {ficha(2, 3, 1, "UN"), ficha(2, 4, 4, "UN"), ficha(2, 5, 100, "CX")}) {
            mvc.perform(post("/api/v1/fichas").with(com("PRODUCAO_GERENCIAR"))
                            .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    @Test
    void republicaAComposicaoDeCadaProdutoMontado() throws Exception {
        criar(ficha(7, 1, 100, "KG").replace("\"PRODUCAO\"", "\"MONTAGEM_VENDA\""));
        criar(ficha(7, 2, 100, "KG"));
        org.mockito.Mockito.clearInvocations(estoque);

        mvc.perform(post("/api/v1/fichas/republicar-montagem").param("empresaId", "7").with(com("PRODUCAO_GERENCIAR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.produtos").value(1));
        org.mockito.Mockito.verify(estoque).publicarComposicao(org.mockito.ArgumentMatchers.argThat(
                c -> c.produtoId() == 1L && c.itens().size() == 1));
        org.mockito.Mockito.verifyNoMoreInteractions(estoque);
    }

    @Test
    void estoqueForaNaoPerdeAFichaEAComposicaoEReenviada() throws Exception {
        org.mockito.Mockito.doThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode.INTEGRACAO_INDISPONIVEL))
                .when(estoque).publicarComposicao(org.mockito.ArgumentMatchers.any());
        criar(ficha(8, 1, 100, "KG").replace("\"PRODUCAO\"", "\"MONTAGEM_VENDA\""));
        publicador.reenviarPendentes();
        assertThat(pendentes()).isEqualTo(1);

        org.mockito.Mockito.reset(estoque);
        publicador.reenviarPendentes();
        publicador.reenviarPendentes();

        org.mockito.Mockito.verify(estoque).publicarComposicao(org.mockito.ArgumentMatchers.argThat(
                c -> c.empresaId() == 8L && c.itens().size() == 1));
        assertThat(pendentes()).isZero();
    }

    private int pendentes() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM composicao_pendente WHERE empresa_id = 8", Integer.class);
    }

    @Test
    void consultarNaoPermiteCadastrar() throws Exception {
        mvc.perform(post("/api/v1/fichas").with(com("PRODUCAO_CONSULTAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(ficha(1, 9, 100, "KG")))
                .andExpect(status().isForbidden());
    }

    @Test
    void insumoInativoOuExcluidoNaoEntraNaFicha() throws Exception {
        org.mockito.Mockito.doThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO))
                .when(catalogo).exigirAtivos(java.util.List.of(199L));

        mvc.perform(post("/api/v1/fichas").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(ficha(1, 40, 199, "KG")))
                .andExpect(status().is(422));
    }
}
