package br.com.cactusdigital.erp.producao.integration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.producao.client.CustoEstoque;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Bolo (10 un) = 2 kg de massa + 0,5 kg de cobertura; a massa (1 kg) usa 800 g de farinha com 20% de perda. */
class CustoIntegrationTest extends BaseIntegrationTest {

    @MockitoBean ProdutoCatalogo catalogo;
    @MockitoBean CustoEstoque custoEstoque;

    @BeforeEach
    void dublar() {
        when(catalogo.buscar(anyLong())).thenAnswer(c -> {
            long id = c.getArgument(0);
            // 203 não tem custo em lugar nenhum; 202 só tem o custo do cadastro
            return new ProdutoInfo(id, "P" + id, "Produto " + id, "KG", id == 202 ? new BigDecimal("10") : null, null,
                    new BigDecimal("9"));
        });
        when(custoEstoque.custosMedios(anyLong(), any())).thenReturn(Map.of(201L, new BigDecimal("5")));
    }

    private String criar(long empresa, long produto, String rendimento, String itens) throws Exception {
        String corpo = """
                {"empresaId":%d,"produtoId":%d,"descricao":"F%d","tipo":"PRODUCAO","rendimento":%s,"itens":[%s]}
                """.formatted(empresa, produto, produto, rendimento, itens);
        return mvc.perform(post("/api/v1/fichas").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString().replaceFirst("(?s)^\\{\"id\":(\\d+).*", "$1");
    }

    private static String item(long produto, String quantidade, String unidade, String perda) {
        return "{\"produtoId\":%d,\"quantidade\":%s,\"unidade\":\"%s\",\"perdaPercentual\":%s}"
                .formatted(produto, quantidade, unidade, perda);
    }

    @Test
    void alertaListaSoFichaAbaixoDoLucroAlvo() throws Exception {
        // preço 9: farinha a 5/kg deixa 44,4% (acima de 30%); 2 kg deixam -11,1%
        criar(20, 300, "1", item(201, "1", "KG", "0"));
        String cara = criar(20, 301, "1", item(201, "2", "KG", "0"));
        criar(20, 302, "1", item(203, "1", "KG", "0"));
        String perfil = mvc.perform(post("/api/v1/perfis-preco").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"empresaId":20,"nome":"Alerta","impostosPercentual":0,"taxasPercentual":0,
                                 "despesasPercentual":0,"lucroPercentual":30,"situacao":"ATIVO"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString().replaceFirst("(?s)^\\{\"id\":(\\d+).*", "$1");

        mvc.perform(get("/api/v1/precos/alertas?perfilId=" + perfil).with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avaliadas").value(2))
                .andExpect(jsonPath("$.naoAvaliadas").value(1))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].fichaId").value(Integer.parseInt(cara)))
                .andExpect(jsonPath("$.itens[0].margemAtualPercentual").value(-11.11));
        mvc.perform(get("/api/v1/precos/alertas?perfilId=" + perfil).with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void explodeMultinivelComPerdaSimulaERegistraHistorico() throws Exception {
        criar(10, 200, "1", item(201, "800", "G", "20"));
        String bolo = criar(10, 100, "10", item(200, "2", "KG", "0") + "," + item(202, "0.5", "KG", "0"));

        // massa: 0,8/0,8 = 1 kg de farinha a 5 = 5/kg; 2 kg = 10; cobertura 0,5 x 10 = 5
        mvc.perform(get("/api/v1/fichas/" + bolo + "/custo").with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custoTotal").value(15.0))
                .andExpect(jsonPath("$.custoUnitario").value(1.5))
                .andExpect(jsonPath("$.completo").value(true))
                .andExpect(jsonPath("$.componentes[0].origem").value("FICHA"))
                .andExpect(jsonPath("$.componentes[0].componentes[0].origem").value("ESTOQUE_MEDIO"))
                .andExpect(jsonPath("$.componentes[1].origem").value("CADASTRO_CUSTO"));

        // farinha +50%: massa passa a 7,5/kg; total 20
        mvc.perform(post("/api/v1/fichas/" + bolo + "/custo/simular").with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ajustes\":[{\"produtoId\":201,\"percentual\":50}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulado.custoTotal").value(20.0))
                .andExpect(jsonPath("$.variacaoPercentual").value(33.33));

        mvc.perform(post("/api/v1/fichas/" + bolo + "/custo/historico").with(com("PRODUCAO_GERENCIAR")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/fichas/" + bolo + "/custo/historico").with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo[0].custoUnitario").value(1.5));

        // sem CUSTO_CONSULTAR os valores não saem
        mvc.perform(get("/api/v1/fichas/" + bolo + "/custo").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custoTotal").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.componentes[0].componentes[0].custoUnitario").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.componentes[0].origem").value("FICHA"));
        mvc.perform(get("/api/v1/fichas/" + bolo + "/custo/historico").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(jsonPath("$.conteudo[0].custoUnitario").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void sugerePrecoPeloPerfilERecusaPerfilQueSomaCem() throws Exception {
        String ficha = criar(12, 100, "1", item(201, "1", "KG", "0"));
        String perfil = """
                {"empresaId":12,"nome":"Varejo","impostosPercentual":20,"taxasPercentual":5,"despesasPercentual":15,
                 "lucroPercentual":%s}
                """;
        mvc.perform(post("/api/v1/perfis-preco").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(perfil.formatted("60")))
                .andExpect(status().isUnprocessableEntity());
        String id = mvc.perform(post("/api/v1/perfis-preco").with(com("PRODUCAO_GERENCIAR"))
                        .contentType(MediaType.APPLICATION_JSON).content(perfil.formatted("10")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString().replaceFirst("(?s)^\\{\"id\":(\\d+).*", "$1");

        // custo 5 ÷ (1 − 50%) = 10; no preço atual (9) sobram 9 − 5 = 44,44% − 40% = 4,44%
        mvc.perform(get("/api/v1/fichas/" + ficha + "/preco").param("perfilId", id).with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoSugerido").value(10.0))
                .andExpect(jsonPath("$.diferenca").value(1.0))
                .andExpect(jsonPath("$.margemAtualPercentual").value(4.44));
    }

    @Test
    void insumoSemCustoMarcaIncompletoEmVezDeZerar() throws Exception {
        String ficha = criar(11, 100, "1", item(201, "1", "KG", "0") + "," + item(203, "1", "KG", "0"));

        mvc.perform(get("/api/v1/fichas/" + ficha + "/custo").with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completo").value(false))
                .andExpect(jsonPath("$.semCusto[0]").value("P203 - Produto 203"))
                .andExpect(jsonPath("$.componentes[1].origem").value("SEM_CUSTO"))
                .andExpect(jsonPath("$.componentes[1].custoTotal").doesNotExist());
    }
}
