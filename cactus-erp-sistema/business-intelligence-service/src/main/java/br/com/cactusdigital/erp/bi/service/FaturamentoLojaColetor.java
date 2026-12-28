package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.entity.FaturamentoDiario;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

/**
 * Faturamento da loja online/app por dia e empresa da loja: pedidos pagos em diante, pelo dia do pagamento
 * (sem ele, o da criação), líquido dos itens de devoluções concluídas. Loja sem empresa vinculada fica de fora.
 */
@Component
public class FaturamentoLojaColetor {

    static final String CANAL = "LOJA";

    private final JdbcTemplate lojaJdbcTemplate;

    @Value("${cactus.bi.faturamento.fuso-horario:America/Sao_Paulo}")
    private String fusoHorario = "America/Sao_Paulo";

    public FaturamentoLojaColetor(JdbcTemplate lojaJdbcTemplate) {
        this.lojaJdbcTemplate = lojaJdbcTemplate;
    }

    public Collection<FaturamentoDiario> coletar(LocalDate inicio, LocalDate fim) {
        ZoneId fuso = ZoneId.of(fusoHorario);
        Map<List<Object>, FaturamentoDiario> linhas = new LinkedHashMap<>();
        lojaJdbcTemplate.query(
                """
                SELECT l.empresa_id, COALESCE(p.data_pagamento, p.data_criacao) AS data_venda, p.valor_total,
                       COALESCE((SELECT SUM(di.quantidade * ip.preco_unitario) FROM devolucao d
                                 JOIN devolucao_item di ON di.devolucao_id = d.id
                                 JOIN item_pedido ip ON ip.id = di.item_pedido_id
                                 WHERE d.pedido_id = p.id AND d.situacao = 'CONCLUIDA'), 0) AS devolvido
                FROM pedido p JOIN loja l ON l.id = p.loja_id
                WHERE l.empresa_id IS NOT NULL
                  AND p.situacao IN ('PAGO', 'EM_SEPARACAO', 'ENVIADO', 'ENTREGUE', 'DEVOLVIDO')
                  AND COALESCE(p.data_pagamento, p.data_criacao) >= ? AND COALESCE(p.data_pagamento, p.data_criacao) < ?
                """,
                (RowCallbackHandler) rs -> {
                    LocalDate dia = rs.getTimestamp("data_venda").toInstant().atZone(fuso).toLocalDate();
                    long empresaId = rs.getLong("empresa_id");
                    BigDecimal bruto = rs.getBigDecimal("valor_total");
                    BigDecimal devolvido = rs.getBigDecimal("devolvido").min(bruto);
                    FaturamentoDiario linha = linhas.computeIfAbsent(List.of(dia, empresaId), chave -> FaturamentoDiario.builder()
                            .dataReferencia(dia).empresaId(empresaId).canal(CANAL).quantidadeVendas(0)
                            .valorBruto(BigDecimal.ZERO).valorDevolvido(BigDecimal.ZERO).valorLiquido(BigDecimal.ZERO)
                            .build());
                    linha.setQuantidadeVendas(linha.getQuantidadeVendas() + 1);
                    linha.setValorBruto(linha.getValorBruto().add(bruto));
                    linha.setValorDevolvido(linha.getValorDevolvido().add(devolvido));
                    linha.setValorLiquido(linha.getValorLiquido().add(bruto.subtract(devolvido)));
                },
                Timestamp.from(inicio.atStartOfDay(fuso).toInstant()), Timestamp.from(fim.plusDays(1).atStartOfDay(fuso).toInstant()));
        return new ArrayList<>(linhas.values());
    }
}
