package br.com.cactusdigital.erp.bi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

/**
 * Custo unitário congelado no movimento de estoque das baixas de venda, por empresa × produto × dia local.
 * Dia sem baixa usa o último custo anterior conhecido; sem nenhum, o item fica sem custo (nunca zero presumido).
 */
@Component
public class CustoVendaColetor {

    private static final int DIAS_ANTERIORES = 90;

    private final JdbcTemplate estoqueJdbcTemplate;

    public CustoVendaColetor(JdbcTemplate estoqueJdbcTemplate) {
        this.estoqueJdbcTemplate = estoqueJdbcTemplate;
    }

    public Custos coletar(LocalDate inicio, LocalDate fim, ZoneId fuso) {
        Map<List<Long>, TreeMap<LocalDate, BigDecimal[]>> somas = new HashMap<>();
        estoqueJdbcTemplate.query("""
                SELECT d.empresa_id, m.produto_id, MIN(m.data_movimento) AS momento,
                       SUM(m.quantidade * m.custo_unitario) AS custo, SUM(m.quantidade) AS quantidade
                FROM estoque_movimento m JOIN deposito d ON d.id = m.deposito_id
                WHERE m.data_movimento >= ? AND m.data_movimento < ? AND m.tipo_movimento = 'SAIDA' AND m.custo_unitario > 0
                  AND m.origem_tipo IN ('VENDA', 'VENDA_PDV', 'VENDA_ONLINE')
                GROUP BY d.empresa_id, m.produto_id, DATE_FORMAT(m.data_movimento, '%Y%m%d%H')
                """,
                (RowCallbackHandler) rs -> {
                    LocalDate dia = rs.getTimestamp("momento").toInstant().atZone(fuso).toLocalDate();
                    BigDecimal[] soma = somas
                            .computeIfAbsent(List.of(rs.getLong("empresa_id"), rs.getLong("produto_id")), c -> new TreeMap<>())
                            .computeIfAbsent(dia, c -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
                    soma[0] = soma[0].add(rs.getBigDecimal("custo"));
                    soma[1] = soma[1].add(rs.getBigDecimal("quantidade"));
                },
                Timestamp.from(inicio.minusDays(DIAS_ANTERIORES).atStartOfDay(fuso).toInstant()),
                Timestamp.from(fim.plusDays(1).atStartOfDay(fuso).toInstant()));
        return (empresaId, produtoId, dia) -> {
            TreeMap<LocalDate, BigDecimal[]> porDia = somas.get(List.of(empresaId, produtoId));
            Map.Entry<LocalDate, BigDecimal[]> entrada = porDia == null ? null : porDia.floorEntry(dia);
            return entrada == null || entrada.getValue()[1].signum() == 0 ? null
                    : entrada.getValue()[0].divide(entrada.getValue()[1], 6, RoundingMode.HALF_UP);
        };
    }

    @FunctionalInterface
    public interface Custos {
        BigDecimal unitario(long empresaId, long produtoId, LocalDate dia);
    }
}
