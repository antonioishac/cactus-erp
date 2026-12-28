package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.entity.FaturamentoDiario;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

class FaturamentoLojaColetorTest {

    @Test
    void somaPorDiaLocalDescontandoDevolucao() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        // 01:00 UTC de 11/03 ainda é dia 10 na loja.
        when(rs.getTimestamp("data_venda")).thenReturn(Timestamp.from(Instant.parse("2026-03-11T01:00:00Z")));
        when(rs.getLong("empresa_id")).thenReturn(1L);
        when(rs.getBigDecimal("valor_total")).thenReturn(new BigDecimal("100"));
        when(rs.getBigDecimal("devolvido")).thenReturn(new BigDecimal("30"));
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        doAnswer(chamada -> {
            RowCallbackHandler linha = chamada.getArgument(1);
            linha.processRow(rs);
            linha.processRow(rs);
            return null;
        }).when(jdbc).query(anyString(), any(RowCallbackHandler.class), any(), any());

        var linhas = new FaturamentoLojaColetor(jdbc).coletar(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 11));

        assertThat(linhas).singleElement().satisfies(l -> {
            assertThat(l.getDataReferencia()).isEqualTo(LocalDate.of(2026, 3, 10));
            assertThat(l.getCanal()).isEqualTo("LOJA");
            assertThat(l.getQuantidadeVendas()).isEqualTo(2);
            assertThat(l.getValorLiquido()).isEqualByComparingTo("140");
        });
    }
}
