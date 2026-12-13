package br.com.cactuserp.pdv.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Campos TEF por pagamento no payload de venda enviado ao ERP (nomes iguais aos lidos por
 * {@code VendaPdvService} do vendas-service). Sem banco: o JdbcTemplate é um stub em memória.
 */
class MontadorPayloadErpPagamentoTefTest {

    private static Map<String, Object> mapa(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static MontadorPayloadErp montadorCom(List<Map<String, Object>> pagamentos) {
        JdbcTemplate stub = new JdbcTemplate() {
            @Override
            public List<Map<String, Object>> queryForList(String sql, Object... args) {
                if (sql.contains("FROM PDV_VENDA_CABECALHO v")) {
                    return List.of(mapa("ID_PDV_CAIXA", 1L, "ID_PDV_OPERADOR", 2L, "CAIXA_NOME", "CX1", "STATUS_VENDA", "F",
                            "DATA_VENDA", Date.valueOf("2026-12-13"), "HORA_VENDA", "10:30:00",
                            "VALOR_TOTAL_PRODUTOS", new BigDecimal("100.00"), "VALOR_FINAL", new BigDecimal("100.00")));
                }
                if (sql.contains("FROM PDV_VENDA_DETALHE")) return new ArrayList<>();
                if (sql.contains("FROM PDV_TOTAL_TIPO_PAGAMENTO")) return pagamentos;
                throw new IllegalStateException("SQL inesperado: " + sql);
            }
        };
        return new MontadorPayloadErp(stub, null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> primeiroPagamento(Map<String, Object> venda) {
        return ((List<Map<String, Object>>) venda.get("pagamentos")).get(0);
    }

    @Test
    void pagamentoComTefLevaAutorizacaoBandeiraParcelasEIdDaTransacao() {
        var pg = mapa("FORMA_ERP", 5L, "CODIGO_PAGAMENTO_NFCE", "03", "DESCRICAO", "CREDITO", "VALOR", new BigDecimal("100.00"),
                "NSU", "123456", "REDE", "CIELO", "CARTAO_DC", "C", "ESTORNO", "N",
                "AUTORIZACAO", "AUT9", "BANDEIRA", "VISA", "PARCELAS", 3, "ID_PDV_TEF_TRANSACAO", 77L);

        Map<String, Object> p = primeiroPagamento(montadorCom(List.of(pg)).venda(10L));

        assertThat(p).containsEntry("autorizacao", "AUT9").containsEntry("bandeira", "VISA")
                .containsEntry("parcelas", 3).containsEntry("tefTransacaoId", 77L)
                .containsEntry("nsu", "123456").containsEntry("rede", "CIELO").containsEntry("estornado", false);
    }

    @Test
    void pagamentoSemTefVaiComCamposNulosSemQuebrar() {
        var pg = mapa("FORMA_ERP", 1L, "CODIGO_PAGAMENTO_NFCE", "01", "DESCRICAO", "DINHEIRO", "VALOR", new BigDecimal("100.00"));

        Map<String, Object> p = primeiroPagamento(montadorCom(List.of(pg)).venda(10L));

        assertThat(p).containsKeys("autorizacao", "bandeira", "parcelas", "tefTransacaoId");
        assertThat(p.get("autorizacao")).isNull();
        assertThat(p.get("bandeira")).isNull();
        assertThat(p.get("parcelas")).isNull();
        assertThat(p.get("tefTransacaoId")).isNull();
        assertThat(p).containsEntry("codigoPagamentoNfce", "01").containsEntry("estornado", false);
    }

    @Test
    void pagamentoEstornadoMarcaEstornado() {
        var pg = mapa("CODIGO_PAGAMENTO_NFCE", "04", "VALOR", new BigDecimal("10.00"), "ESTORNO", "S", "ID_PDV_TEF_TRANSACAO", 8L);

        assertThat(primeiroPagamento(montadorCom(List.of(pg)).venda(10L))).containsEntry("estornado", true);
    }
}
