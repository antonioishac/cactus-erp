package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.entity.FaturamentoDimensaoDiario;
import br.com.cactusdigital.erp.bi.entity.ProdutoDim;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.ProdutoDimRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.util.ReflectionTestUtils;

class FaturamentoDimensaoEtlServiceTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 10);

    private final FakeJdbc vendas = new FakeJdbc();
    private final FakeJdbc cadastro = new FakeJdbc();
    private final FakeJdbc estoque = new FakeJdbc();
    private final ProdutoDimRepository produtoDimRepository = mock(ProdutoDimRepository.class);
    private final FaturamentoDimensaoDiarioRepository repository = mock(FaturamentoDimensaoDiarioRepository.class);
    private final FaturamentoDimensaoEtlService etl = new FaturamentoDimensaoEtlService(cadastro, vendas, new FakeJdbc(),
            new CustoVendaColetor(estoque), produtoDimRepository, repository);

    FaturamentoDimensaoEtlServiceTest() {
        ReflectionTestUtils.setField(etl, "fusoHorario", "America/Sao_Paulo");
    }

    @Test
    @SuppressWarnings("unchecked")
    void agregaVendedorProdutoEFormaDePagamentoComNomesDenormalizados() {
        // 23:30 local de 10/03 = 02:30 UTC de 11/03 — tem que cair no dia 10 (dia LOCAL da loja).
        Timestamp tardeLocal = Timestamp.from(DIA.atTime(23, 30).atZone(ZoneId.of("America/Sao_Paulo")).toInstant());

        vendas.add("FROM venda_cabecalho WHERE", row("data_venda", DIA, "empresa_id", 1L, "vendedor_id", 7L, "quantidade", 3, "valor", new BigDecimal("900")));
        vendas.add("JOIN venda_item", row("data_venda", DIA, "empresa_id", 1L, "produto_id", 50L, "quantidade", 2, "itens", new BigDecimal("6"), "valor", new BigDecimal("600")));
        vendas.add("JOIN venda_condicoes_pagamento", row("data_venda", DIA, "empresa_id", 1L, "condicoes_pagamento_id", 4L, "nome", "30 dias", "quantidade", 3, "valor", new BigDecimal("900")));
        vendas.add("JOIN venda_pdv_item", row("empresa_id", 1L, "data_hora_venda", tardeLocal, "produto_id", 50L, "itens", new BigDecimal("1"), "valor", new BigDecimal("40")));
        vendas.add("JOIN venda_pdv_item", row("empresa_id", 1L, "data_hora_venda", tardeLocal, "produto_id", 50L, "itens", new BigDecimal("2"), "valor", new BigDecimal("80")));
        vendas.add("JOIN venda_pdv_pagamento", row("empresa_id", 1L, "data_hora_venda", tardeLocal, "forma_pagamento_id", 9L, "codigo_pagamento_nfce", "17", "descricao", "PIX", "valor", new BigDecimal("70")));
        vendas.add("JOIN venda_pdv_pagamento", row("empresa_id", 1L, "data_hora_venda", tardeLocal, "forma_pagamento_id", null, "codigo_pagamento_nfce", "99", "descricao", "Outros", "valor", new BigDecimal("50")));
        vendas.add("FROM vendedor", row("id", 7L, "colaborador_id", 70L));
        cadastro.add("FROM colaborador", row("id", 70L, "nome", "Ana Souza"));
        cadastro.add("FROM forma_pagamento", row("id", 9L, "descricao", "Pix"));
        estoque.add("FROM estoque_movimento", row("empresa_id", 1L, "produto_id", 50L, "momento", tardeLocal,
                "custo", new BigDecimal("100"), "quantidade", new BigDecimal("10")));
        when(produtoDimRepository.findByProdutoIdIn(any())).thenReturn(List.of(ProdutoDim.builder().produtoId(50L).nome("Arroz 5kg").build()));

        etl.gerar(DIA.minusDays(30), DIA);

        ArgumentCaptor<List<FaturamentoDimensaoDiario>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteByPeriodo(DIA.minusDays(30), DIA);
        verify(repository).saveAll(captor.capture());
        List<FaturamentoDimensaoDiario> salvos = captor.getValue();

        FaturamentoDimensaoDiario vendedor = achar(salvos, DimensaoFaturamento.VENDEDOR, "B2B", "7");
        assertThat(vendedor.getNome()).isEqualTo("Ana Souza");
        assertThat(vendedor.getQuantidadeVendas()).isEqualTo(3);
        assertThat(vendedor.getValor()).isEqualByComparingTo("900");

        FaturamentoDimensaoDiario produtoB2b = achar(salvos, DimensaoFaturamento.PRODUTO, "B2B", "50");
        assertThat(produtoB2b.getNome()).isEqualTo("Arroz 5kg");
        assertThat(produtoB2b.getQuantidadeItens()).isEqualByComparingTo("6");

        FaturamentoDimensaoDiario produtoPdv = achar(salvos, DimensaoFaturamento.PRODUTO, "PDV", "50");
        assertThat(produtoPdv.getDataReferencia()).isEqualTo(DIA);
        assertThat(produtoPdv.getQuantidadeVendas()).isEqualTo(2);
        assertThat(produtoPdv.getQuantidadeItens()).isEqualByComparingTo("3");
        assertThat(produtoPdv.getValor()).isEqualByComparingTo("120");
        assertThat(produtoPdv.getCusto()).isEqualByComparingTo("30");
        assertThat(produtoPdv.getValorCusteado()).isEqualByComparingTo("120");

        assertThat(achar(salvos, DimensaoFaturamento.FORMA_PAGAMENTO, "B2B", "COND-4").getNome()).isEqualTo("30 dias");
        FaturamentoDimensaoDiario pix = achar(salvos, DimensaoFaturamento.FORMA_PAGAMENTO, "PDV", "FP-9");
        assertThat(pix.getNome()).isEqualTo("Pix");
        assertThat(pix.getValor()).isEqualByComparingTo("70");
        FaturamentoDimensaoDiario semCadastro = achar(salvos, DimensaoFaturamento.FORMA_PAGAMENTO, "PDV", "TPAG-99");
        assertThat(semCadastro.getNome()).isEqualTo("Outros");
        assertThat(salvos).hasSize(6);
    }

    @Test
    void semVendasNaJanelaLimpaOPeriodoENaoConsultaNomes() {
        etl.gerar(DIA.minusDays(30), DIA);

        verify(repository).deleteByPeriodo(DIA.minusDays(30), DIA);
        verify(repository).saveAll(List.of());
        assertThat(cadastro.consultas).isEmpty();
    }

    private static FaturamentoDimensaoDiario achar(List<FaturamentoDimensaoDiario> lista, DimensaoFaturamento dimensao, String canal, String chave) {
        return lista.stream()
                .filter(l -> l.getDimensao() == dimensao && l.getCanal().equals(canal) && l.getChave().equals(chave))
                .findFirst().orElseThrow(() -> new AssertionError("linha não encontrada: " + dimensao + "/" + canal + "/" + chave));
    }

    private static Map<String, Object> row(Object... pares) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            mapa.put((String) pares[i], pares[i + 1]);
        }
        return mapa;
    }

    /** JdbcTemplate sem banco: devolve linhas pré-cadastradas pelo trecho do SQL e as entrega ao handler. */
    private static final class FakeJdbc extends JdbcTemplate {
        private final Map<String, List<Map<String, Object>>> linhasPorTrecho = new LinkedHashMap<>();
        private final List<String> consultas = new ArrayList<>();

        void add(String trechoSql, Map<String, Object> linha) {
            linhasPorTrecho.computeIfAbsent(trechoSql, k -> new ArrayList<>()).add(linha);
        }

        @Override
        public void query(String sql, RowCallbackHandler rch, Object... args) {
            executar(sql, rch);
        }

        @Override
        public void query(String sql, RowCallbackHandler rch) {
            executar(sql, rch);
        }

        private void executar(String sql, RowCallbackHandler rch) {
            consultas.add(sql);
            String normalizado = sql.replaceAll("\\s+", " ");
            linhasPorTrecho.forEach((trecho, linhas) -> {
                if (normalizado.contains(trecho)) {
                    try {
                        for (Map<String, Object> linha : linhas) {
                            rch.processRow(resultSet(linha));
                        }
                    } catch (SQLException e) {
                        throw new IllegalStateException(e);
                    }
                }
            });
        }

        private static ResultSet resultSet(Map<String, Object> linha) throws SQLException {
            ResultSet rs = mock(ResultSet.class);
            boolean[] ultimoNulo = {false};
            when(rs.getLong(any(String.class))).thenAnswer(i -> {
                Object valor = linha.get(i.<String>getArgument(0));
                ultimoNulo[0] = valor == null;
                return valor == null ? 0L : ((Number) valor).longValue();
            });
            when(rs.wasNull()).thenAnswer(i -> ultimoNulo[0]);
            when(rs.getInt(any(String.class))).thenAnswer(i -> ((Number) linha.get(i.<String>getArgument(0))).intValue());
            when(rs.getString(any(String.class))).thenAnswer(i -> (String) linha.get(i.<String>getArgument(0)));
            when(rs.getBigDecimal(any(String.class))).thenAnswer(i -> (BigDecimal) linha.get(i.<String>getArgument(0)));
            when(rs.getTimestamp(any(String.class))).thenAnswer(i -> (Timestamp) linha.get(i.<String>getArgument(0)));
            when(rs.getObject(any(String.class), any(Class.class))).thenAnswer(i -> linha.get(i.<String>getArgument(0)));
            return rs;
        }
    }
}
