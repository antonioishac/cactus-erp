package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.frete.ProvedorFrete;
import br.com.cactusdigital.erp.loja.frete.VolumeFrete;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Frete por itens (peso/dimensões com fallback variante → produto → loja → global, volumes repassados ao provedor) e
 * cupom FRETE_GRATIS. O provedor ativo é um gravador de teste — nada de rede.
 */
@Testcontainers
@SpringBootTest(properties = "cactus.loja.frete.provedor=GRAVADOR")
class FreteDimensoesCupomIntegrationTest {

    static final List<List<VolumeFrete>> RECEBIDOS = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class Config {
        @Bean
        ProvedorFrete provedorGravador() {
            return new ProvedorFrete() {
                @Override
                public String nome() {
                    return "GRAVADOR";
                }

                @Override
                public List<OpcaoFrete> cotar(String cep, BigDecimal peso, BigDecimal valor) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public List<OpcaoFrete> cotarVolumes(String cep, List<VolumeFrete> volumes) {
                    RECEBIDOS.add(volumes);
                    return List.of(new OpcaoFrete("ME_1", "Correios - PAC", new BigDecimal("30.00"), 6));
                }
            };
        }
    }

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
    long lojaId;
    long produtoId;
    long varianteId;
    String subdominio;

    @BeforeEach
    void preparar() {
        RECEBIDOS.clear();
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        subdominio = "fd" + sufixo;
        jdbc.update("INSERT INTO loja (nome, subdominio, situacao_assinatura, situacao, data_criacao, data_atualizacao) VALUES ('Loja Fd', ?, 'ATIVA', 'A', NOW(6), NOW(6))", subdominio);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        produtoId = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 10, '61091000', NOW(6), NOW(6))
                """, produtoId, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private String cotacaoJson(int qtd, String cupom) {
        return "{\"cep\":\"01310100\",\"itens\":[{\"varianteId\":" + varianteId + ",\"quantidade\":" + qtd + "}]"
                + (cupom != null ? ",\"cupom\":\"" + cupom + "\"" : "") + "}";
    }

    private String carrinho(int quantidade) throws Exception {
        String c = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(c);
        assertThat(m.find()).isTrue();
        mvc.perform(post("/api/v1/carrinhos/" + m.group(1) + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":" + quantidade + "}")).andExpect(status().isCreated());
        return m.group(1);
    }

    @Test
    void semNenhumDadoUsaPadraoGlobalDe300gECaixaMinima() throws Exception {
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, null)))
                .andExpect(status().isOk());

        VolumeFrete v = RECEBIDOS.get(0).get(0);
        assertThat(v.pesoKg()).isEqualByComparingTo("0.3");
        assertThat(new int[] {v.comprimentoCm(), v.larguraCm(), v.alturaCm()}).containsExactly(16, 11, 5);
        assertThat(v.valorDeclarado()).isEqualByComparingTo("50");
    }

    @Test
    void fallbackCampoACampoVariantePrimeiroDepoisProdutoDepoisLoja() throws Exception {
        jdbc.update("UPDATE loja SET peso_padrao_kg = 2, comprimento_padrao_cm = 30, largura_padrao_cm = 20, altura_padrao_cm = 10 WHERE id = ?", lojaId);
        jdbc.update("UPDATE produto_loja SET peso_kg = 1, largura_cm = 22 WHERE id = ?", produtoId);
        jdbc.update("UPDATE variante_produto_loja SET peso_kg = 0.5, comprimento_cm = 40 WHERE id = ?", varianteId);

        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(2, null)))
                .andExpect(status().isOk());

        // Item: peso 0,5 (variante), 40 (variante) × 22 (produto) × 10 (loja). 2 unidades empilham: altura 20.
        VolumeFrete v = RECEBIDOS.get(0).get(0);
        assertThat(RECEBIDOS.get(0)).hasSize(1);
        assertThat(v.pesoKg()).isEqualByComparingTo("1.0");
        assertThat(new int[] {v.comprimentoCm(), v.larguraCm(), v.alturaCm()}).containsExactly(40, 22, 20);
        assertThat(v.valorDeclarado()).isEqualByComparingTo("100");
    }

    @Test
    void carrinhoRepassaAoProvedorOsMesmosVolumesDosItens() throws Exception {
        jdbc.update("UPDATE variante_produto_loja SET peso_kg = 12, comprimento_cm = 60, largura_cm = 40, altura_cm = 30 WHERE id = ?", varianteId);
        String token = carrinho(3); // 36 kg > 30 → 2 volumes de 18 kg

        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310100")).andExpect(status().isOk())
                .andExpect(jsonPath("$[1].servico", is("ME_1")));

        assertThat(RECEBIDOS.get(0)).hasSize(2);
        assertThat(RECEBIDOS.get(0).get(0).pesoKg()).isEqualByComparingTo("18");
        assertThat(RECEBIDOS.get(0).get(0).pesoCobravelKg()).isEqualByComparingTo("18"); // cubado 1,5 × 12 = 18 kg
    }

    @Test
    void cupomFreteGratisZeraOFreteNaCotacaoENoCheckoutEConsomeUmUso() throws Exception {
        mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"fretefree\",\"tipo\":\"FRETE_GRATIS\",\"valor\":0,\"usosMaximos\":1}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tipo", is("FRETE_GRATIS")));

        // Sem cupom: paga; cupom inexistente é ignorado na simulação; com o código: grátis.
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, null)))
                .andExpect(jsonPath("$.opcoes[1].valor", is(30.0))).andExpect(jsonPath("$.opcoes[1].gratis", is(false)));
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, "NAOEXISTE")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(30.0)));
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, "FRETEFREE")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(0.0))).andExpect(jsonPath("$.opcoes[1].valorOriginal", is(30.0)))
                .andExpect(jsonPath("$.opcoes[1].gratis", is(true)))
                .andExpect(jsonPath("$.opcoes[1].gratisPorCupom", is(true)))
                .andExpect(jsonPath("$.opcoes[0].gratisPorCupom", is(false))); // retirada nunca é "por cupom"
        assertThat(usos("FRETEFREE")).isZero(); // simular não gasta uso

        String token = carrinho(1);
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310100").param("cupom", "fretefree"))
                .andExpect(jsonPath("$[1].valor", is(0.0)));

        mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\",\"cepEntrega\":\"01310100\",\"servicoFrete\":\"ME_1\",\"cupom\":\"FRETEFREE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorFrete", is(0.0)))
                .andExpect(jsonPath("$.valorDesconto", is(0.0)))
                .andExpect(jsonPath("$.valorTotal", is(50.0)))
                .andExpect(jsonPath("$.cupomCodigo", is("FRETEFREE")));
        assertThat(usos("FRETEFREE")).isEqualTo(1);

        // Esgotado: o checkout seguinte com o mesmo código é recusado (422).
        String outro = carrinho(1);
        mvc.perform(post("/api/v1/carrinhos/" + outro + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\",\"cepEntrega\":\"01310100\",\"servicoFrete\":\"ME_1\",\"cupom\":\"FRETEFREE\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void freteGratisPorValorMinimoDaLojaNaoEhMarcadoComoCupom() throws Exception {
        jdbc.update("UPDATE loja SET frete_gratis_acima = 50.00 WHERE id = ?", lojaId);
        // Sem cupom: 1 unidade (R$ 50) atinge o limite da loja -> grátis pelo valor, gratisPorCupom falso.
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, null)))
                .andExpect(jsonPath("$.opcoes[1].valor", is(0.0)))
                .andExpect(jsonPath("$.opcoes[1].gratis", is(true)))
                .andExpect(jsonPath("$.opcoes[1].gratisPorCupom", is(false)));

        // Com cupom FRETE_GRATIS, mas o valor mínimo já zera o frete: o motivo continua sendo o valor, não o cupom.
        mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"FRETEVAL\",\"tipo\":\"FRETE_GRATIS\",\"valor\":0}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, "FRETEVAL")))
                .andExpect(jsonPath("$.opcoes[1].gratis", is(true)))
                .andExpect(jsonPath("$.opcoes[1].gratisPorCupom", is(false)));
    }

    @Test
    void cupomFreteGratisNaoAceitaRestricaoDeProdutoNemValorMinimoAbaixoDoPedido() throws Exception {
        mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"RESTRITO\",\"tipo\":\"FRETE_GRATIS\",\"valor\":0,\"produtoLojaId\":" + produtoId + "}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"MIN100\",\"tipo\":\"FRETE_GRATIS\",\"valor\":0,\"valorMinimo\":100}"))
                .andExpect(status().isCreated());

        // 1 unidade (R$ 50) não atinge o mínimo: o cupom não concede frete grátis; 2 unidades (R$ 100) sim.
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, "MIN100")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(30.0)));
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(2, "MIN100")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(0.0)));
        // O desconto de valor fixo comum continua sem tocar no frete.
        mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"DEZ\",\"tipo\":\"VALOR_FIXO\",\"valor\":10}")).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/vitrine/" + subdominio + "/frete/cotacao").contentType(MediaType.APPLICATION_JSON).content(cotacaoJson(1, "DEZ")))
                .andExpect(jsonPath("$.opcoes[1].valor", is(30.0)));
    }

    private int usos(String codigo) {
        return jdbc.queryForObject("SELECT usos_realizados FROM cupom_loja WHERE loja_id = ? AND codigo = ?", Integer.class, lojaId, codigo);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor lojista() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR"), new SimpleGrantedAuthority("LOJA_CONSULTAR"));
    }
}
