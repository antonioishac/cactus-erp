package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.entity.EstoqueDiario;
import br.com.cactusdigital.erp.bi.repository.EstoqueDiarioRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carga diária de {@code estoque_diario}. O CMV vem do custo gravado em cada movimento e é recalculado na janela
 * (vendas do PDV chegam atrasadas); o valor do estoque é a posição atual, então só é gravado para o dia de hoje.
 */
@Service
public class EstoqueDiarioEtlService {

    private final JdbcTemplate estoque;
    private final EstoqueDiarioRepository repository;
    private final ZoneId fuso;

    public EstoqueDiarioEtlService(JdbcTemplate estoqueJdbcTemplate, EstoqueDiarioRepository repository,
            @Value("${cactus.bi.faturamento.fuso-horario:America/Sao_Paulo}") String fuso) {
        this.estoque = estoqueJdbcTemplate;
        this.repository = repository;
        this.fuso = ZoneId.of(fuso);
    }

    record Chave(Long empresaId, LocalDate dia) {
    }

    @Transactional
    public void gerar(LocalDate inicio, LocalDate fim) {
        Map<Chave, EstoqueDiario> linhas = new HashMap<>();
        repository.findByDataReferenciaBetween(inicio, fim).forEach(linha -> {
            linha.setCmv(BigDecimal.ZERO);
            linhas.put(new Chave(linha.getEmpresaId(), linha.getDataReferencia()), linha);
        });

        // agrupado por hora UTC no banco; o dia local é resolvido aqui
        estoque.query("""
                SELECT d.empresa_id, MIN(m.data_movimento) AS momento,
                       SUM(IF(m.tipo_movimento = 'SAIDA', 1, -1) * m.quantidade * COALESCE(m.custo_unitario, 0)) AS custo
                FROM estoque_movimento m JOIN deposito d ON d.id = m.deposito_id
                WHERE m.data_movimento >= ? AND m.data_movimento < ?
                  AND ((m.tipo_movimento = 'SAIDA' AND m.origem_tipo IN ('VENDA', 'VENDA_PDV', 'VENDA_ONLINE'))
                    OR (m.tipo_movimento IN ('ENTRADA', 'DEVOLUCAO')
                        AND m.origem_tipo IN ('ESTORNO_VENDA', 'DEVOLUCAO_PDV', 'ESTORNO_VENDA_ONLINE', 'DEVOLUCAO_NFE')))
                GROUP BY d.empresa_id, DATE_FORMAT(m.data_movimento, '%Y%m%d%H')
                """,
                (RowCallbackHandler) rs -> {
                    LocalDate dia = rs.getTimestamp("momento").toInstant().atZone(fuso).toLocalDate();
                    EstoqueDiario linha = linha(linhas, rs.getLong("empresa_id"), dia);
                    linha.setCmv(linha.getCmv().add(rs.getBigDecimal("custo")));
                },
                Timestamp.from(inicio.atStartOfDay(fuso).toInstant()),
                Timestamp.from(fim.plusDays(1).atStartOfDay(fuso).toInstant()));

        if (fim.equals(LocalDate.now(fuso))) {
            estoque.query("""
                    SELECT d.empresa_id, SUM(GREATEST(s.quantidade, 0) * s.custo_medio_ponderado) AS valor
                    FROM saldo_estoque s JOIN deposito d ON d.id = s.deposito_id
                    WHERE d.situacao = 'A'
                    GROUP BY d.empresa_id
                    """,
                    (RowCallbackHandler) rs -> linha(linhas, rs.getLong("empresa_id"), fim)
                            .setValorEstoque(rs.getBigDecimal("valor")));
        }
        repository.saveAll(linhas.values());
    }

    private static EstoqueDiario linha(Map<Chave, EstoqueDiario> linhas, Long empresaId, LocalDate dia) {
        return linhas.computeIfAbsent(new Chave(empresaId, dia), c -> EstoqueDiario.builder()
                .empresaId(c.empresaId()).dataReferencia(c.dia()).cmv(BigDecimal.ZERO).build());
    }
}
