package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import br.com.cactuserp.pdv.PdvApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Sincronização ERP → PDV (pull) com ERP SIMULADO e o banco real do schema de teste {@code cactus_pdv_e2e}
 * (nunca o {@code cactus_pdv}). Prova o contrato do cursor: avança só depois da última página gravada, não avança com
 * falha de página nem de registro, a rodada seguinte repete do cursor antigo (idempotente, sem duplicar) e envia o
 * cursor ao ERP no parâmetro {@code desde}. Sem {@code @Transactional}: o pull usa transação por registro e uma falha
 * deixaria a transação do teste marcada para rollback; a massa (IDs de ERP 9.9xx.xxx) e a tabela de cursores são
 * restauradas ao final.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3",
        "cactus.pdv.sync.habilitado=true",
        "cactus.pdv.sync.loja-id=1"})
class SincronizacaoPullCursorIT {

    private static final long A = 9_900_001L, B = 9_900_002L, C = 9_900_003L;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired SincronizacaoPullService service;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ErpSincronizacaoClient client;

    private List<Map<String, Object>> cursoresOriginais;
    /** Parâmetros {@code desde} recebidos pelo ERP simulado nas chamadas de produto. */
    private final List<Object> desdeRecebidos = new ArrayList<>();

    @BeforeEach
    void preparar() {
        cursoresOriginais = jdbc.queryForList("SELECT * FROM SINCRONIZACAO_CURSOR");
        jdbc.update("DELETE FROM SINCRONIZACAO_CURSOR");
        limparMassa();
        when(client.configurado()).thenReturn(true);
        // Tudo o que não é produto responde vazio (a rodada completa chama todas as entidades).
        when(client.get(anyString(), anyMap())).thenAnswer(inv -> {
            String caminho = inv.getArgument(0);
            if (caminho.endsWith("/formas-pagamento") || caminho.endsWith("/clientes") || caminho.endsWith("/saldos")) {
                return pagina(List.of(), true, null);
            }
            if (caminho.endsWith("/operadores")) return JSON.createArrayNode();
            throw new IllegalStateException("fora do foco do teste: " + caminho); // configuração da loja
        });
    }

    @AfterEach
    void restaurar() {
        limparMassa();
        jdbc.update("DELETE FROM SINCRONIZACAO_CURSOR");
        for (Map<String, Object> c : cursoresOriginais) {
            jdbc.update("INSERT INTO SINCRONIZACAO_CURSOR (ENTIDADE, CURSOR_ATUAL, DATA_ULTIMA_EXECUCAO, ULTIMO_ERRO) VALUES (?,?,?,?)",
                    c.get("ENTIDADE"), c.get("CURSOR_ATUAL"), c.get("DATA_ULTIMA_EXECUCAO"), c.get("ULTIMO_ERRO"));
        }
    }

    private void limparMassa() {
        jdbc.update("DELETE FROM PRODUTO_FAIXA_PRECO WHERE ID_PRODUTO IN (SELECT ID FROM PRODUTO WHERE ID_ERP >= 9900000)");
        jdbc.update("DELETE FROM PRODUTO_IMAGEM WHERE ID_PRODUTO IN (SELECT ID FROM PRODUTO WHERE ID_ERP >= 9900000)");
        jdbc.update("DELETE FROM PRODUTO WHERE ID_ERP >= 9900000");
    }

    private com.fasterxml.jackson.databind.node.ObjectNode produto(long id, String nome) {
        var n = JSON.createObjectNode().put("id", id).put("gtin", "79" + id).put("valorVenda", "4.50").put("situacao", "ATIVO");
        if (nome != null) n.put("nome", nome).put("descricao", nome).put("descricaoPdv", nome);
        return n;
    }

    /** Faixa de preço com data ilegível: falha determinística na importação do registro (independe do sql_mode). */
    private JsonNode comFaixaInvalida(com.fasterxml.jackson.databind.node.ObjectNode p) {
        p.putArray("faixasPreco").addObject().put("quantidadeMinima", "10").put("valorUnitario", "3.90").put("dataInicio", "ontem");
        return p;
    }

    private JsonNode pagina(List<JsonNode> itens, boolean ultima, String proximoCursor) {
        var raiz = JSON.createObjectNode();
        raiz.putArray("conteudo").addAll(itens);
        raiz.put("ultimaPagina", ultima);
        if (proximoCursor != null) raiz.put("proximoCursor", proximoCursor);
        return raiz;
    }

    /** ERP de produtos em duas páginas; a página 1 pode falhar (queda de rede) e a página 0 traz um registro configurável. */
    private void erpProdutos(JsonNode registroA, boolean paginaUmFalha) {
        when(client.get(eq("/api/v1/sync/produtos"), anyMap())).thenAnswer(inv -> {
            Map<String, Object> p = inv.getArgument(1);
            desdeRecebidos.add(p.get("desde"));
            if (((Number) p.get("pagina")).intValue() == 0) {
                return pagina(List.of(registroA, produto(B, "Produto B")), false, "2026-12-19T10:00:00");
            }
            if (paginaUmFalha) throw new IllegalStateException("ERP respondeu 503 em GET /api/v1/sync/produtos");
            return pagina(List.of(produto(C, "Produto C")), true, "2026-12-19T10:05:00");
        });
    }

    private String cursorProduto() {
        return jdbc.queryForList("SELECT CURSOR_ATUAL FROM SINCRONIZACAO_CURSOR WHERE ENTIDADE='PRODUTO'", String.class)
                .stream().map(java.util.Optional::ofNullable).findFirst().flatMap(o -> o).orElse(null);
    }

    private String erroProduto() {
        return jdbc.queryForList("SELECT ULTIMO_ERRO FROM SINCRONIZACAO_CURSOR WHERE ENTIDADE='PRODUTO'", String.class)
                .stream().map(java.util.Optional::ofNullable).findFirst().flatMap(o -> o).orElse(null);
    }

    private int produtosDeTeste() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP >= 9900000", Integer.class);
    }

    @Test
    void cursorSoAvancaDepoisDaUltimaPaginaERodadaSeguinteEnviaODesde() {
        erpProdutos(produto(A, "Produto A"), false);

        service.executar();

        assertThat(produtosDeTeste()).isEqualTo(3);
        assertThat(cursorProduto()).isEqualTo("2026-12-19T10:05:00"); // o da ÚLTIMA página
        assertThat(erroProduto()).isNull();

        desdeRecebidos.clear();
        service.executar();
        assertThat(desdeRecebidos).as("2ª rodada pede a partir do cursor gravado").containsOnly("2026-12-19T10:05:00");
        assertThat(produtosDeTeste()).as("sem duplicar").isEqualTo(3);
    }

    @Test
    void quedaNaSegundaPaginaMantemOCursorRegistraOErroERetentativaConverge() {
        erpProdutos(produto(A, "Produto A"), true);

        service.executar();

        assertThat(cursorProduto()).as("cursor antigo (carga completa), não o da página 0").isNull();
        assertThat(erroProduto()).contains("503");

        erpProdutos(produto(A, "Produto A"), false); // ERP voltou
        service.executar();

        assertThat(cursorProduto()).isEqualTo("2026-12-19T10:05:00");
        assertThat(erroProduto()).isNull();
        assertThat(produtosDeTeste()).as("retentativa repete a página 0 sem duplicar").isEqualTo(3);
    }

    @Test
    void registroComDefeitoNaoDerrubaOsDemaisNemAvancaOCursorAteSerCorrigido() {
        erpProdutos(comFaixaInvalida(produto(A, "Produto A")), false);

        service.executar();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP IN (?,?)", Integer.class, B, C))
                .as("os registros bons da mesma rodada foram gravados").isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = ?", Integer.class, A)).isZero();
        assertThat(cursorProduto()).as("não avança: o defeituoso será reenviado").isNull();
        assertThat(erroProduto()).contains("1 registro(s) com erro").contains("#" + A);

        erpProdutos(produto(A, "Produto A corrigido"), false); // corrigido no ERP
        service.executar();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP = ?", Integer.class, A)).isEqualTo(1);
        assertThat(cursorProduto()).isEqualTo("2026-12-19T10:05:00");
        assertThat(erroProduto()).isNull();
        assertThat(produtosDeTeste()).isEqualTo(3);
    }
}
