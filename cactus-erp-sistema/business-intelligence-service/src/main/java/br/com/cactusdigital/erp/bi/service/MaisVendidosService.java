package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.CanalVenda;
import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.VendaFaixaResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

/**
 * Mais vendidos e em alta/queda, AO VIVO no schema de vendas (o cubo do ETL não tem hora e só atualiza à noite).
 * Mesmo critério do {@link FaturamentoDimensaoEtlService}: B2B CONFIRMADA + PDV FECHADA sem cancelados e líquido de
 * devolução. O período anterior é o mesmo trecho decorrido (ontem até agora, semana passada até o mesmo dia...).
 * Venda B2B não tem hora: fica fora do recorte por hora.
 */
@Service
public class MaisVendidosService {

    private static final DateTimeFormatter HORA_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private static final String PDV_ITENS = """
            FROM venda_pdv v JOIN venda_pdv_item i ON i.venda_pdv_id = v.id
            LEFT JOIN (SELECT venda_pdv_item_id, SUM(valor_devolvido) AS devolvido FROM venda_pdv_devolucao
                       GROUP BY venda_pdv_item_id) d ON d.venda_pdv_item_id = i.id
            WHERE v.situacao = 'FECHADA' AND i.cancelado = 0 AND v.data_hora_venda >= ? AND v.data_hora_venda < ?
            """;
    private static final String PDV_SOMAS =
            "SUM(i.quantidade - i.quantidade_devolvida) AS quantidade, SUM(i.valor_total - COALESCE(d.devolvido, 0)) AS valor ";
    private static final String B2B_ITENS = """
            FROM venda_cabecalho v JOIN venda_item i ON i.venda_id = v.id
            WHERE v.situacao = 'CONFIRMADA' AND v.data_venda BETWEEN ? AND ?
            """;
    private static final String B2B_SOMAS =
            "SUM(i.quantidade) AS quantidade, SUM(COALESCE(i.valor_total, i.quantidade * i.valor_unitario)) AS valor ";

    private static final String LOJA_ITENS = """
            FROM pedido v JOIN loja l ON l.id = v.loja_id JOIN item_pedido i ON i.pedido_id = v.id
            JOIN variante_produto_loja vp ON vp.id = i.variante_produto_loja_id
            LEFT JOIN (SELECT di.item_pedido_id, SUM(di.quantidade) AS devolvida FROM devolucao dv
                       JOIN devolucao_item di ON di.devolucao_id = dv.id WHERE dv.situacao = 'CONCLUIDA'
                       GROUP BY di.item_pedido_id) d ON d.item_pedido_id = i.id
            WHERE l.empresa_id IS NOT NULL AND vp.produto_erp_id IS NOT NULL
              AND v.situacao IN ('PAGO', 'EM_SEPARACAO', 'ENVIADO', 'ENTREGUE', 'DEVOLVIDO')
              AND COALESCE(v.data_pagamento, v.data_criacao) >= ? AND COALESCE(v.data_pagamento, v.data_criacao) < ?
            """;
    private static final String LOJA_SOMAS = 
            "SUM(i.quantidade - COALESCE(d.devolvida, 0)) AS quantidade, "
                    + "SUM(i.valor_total - COALESCE(d.devolvida, 0) * i.preco_unitario) AS valor ";

    private final JdbcTemplate loja;
    private final JdbcTemplate vendas;
    private final JdbcTemplate cadastro;
    private final JdbcTemplate estoque;
    private final ZoneId fuso;

    public MaisVendidosService(JdbcTemplate vendasJdbcTemplate, JdbcTemplate cadastroJdbcTemplate, JdbcTemplate estoqueJdbcTemplate,
                               JdbcTemplate lojaJdbcTemplate,
                               @Value("${cactus.bi.faturamento.fuso-horario:America/Sao_Paulo}") String fusoHorario) {
        this.vendas = vendasJdbcTemplate;
        this.loja = lojaJdbcTemplate;
        this.cadastro = cadastroJdbcTemplate;
        this.estoque = estoqueJdbcTemplate;
        this.fuso = ZoneId.of(fusoHorario);
    }

    public record Janela(ZonedDateTime de, ZonedDateTime ate) {
        public LocalDate inicio() {
            return de.toLocalDate();
        }

        public LocalDate fim() {
            return ate.toLocalDate();
        }
    }

    record Total(BigDecimal quantidade, BigDecimal valor) {
        static final Total ZERO = new Total(BigDecimal.ZERO, BigDecimal.ZERO);

        Total mais(Total o) {
            return new Total(quantidade.add(o.quantidade), valor.add(o.valor));
        }
    }

    public record Resultado(Janela atual, Janela anterior, BigDecimal valorTotal, BigDecimal valorTotalAnterior,
                            List<MaisVendidoItemResponse> itens) {
    }

    public record Faixas(List<VendaFaixaResponse> porHora, List<VendaFaixaResponse> porDiaSemana) {
    }

    public Resultado ranking(PeriodoMaisVendidos periodo, Long empresaId, CanalVenda canal, OrdemMaisVendidos ordem, boolean comCusto) {
        Janela atual = janela(periodo, ZonedDateTime.now(fuso));
        Janela anterior = anterior(periodo, atual);
        Map<Long, Total> agora = porProduto(atual, empresaId, canal);
        Map<Long, Total> antes = porProduto(anterior, empresaId, canal);
        Map<Long, BigDecimal> custos = comCusto ? custos(empresaId) : Map.of();
        return new Resultado(atual, anterior, soma(agora), soma(antes), comNomes(montar(agora, antes, custos, ordem)));
    }

    /** Início do período corrente no fuso configurado. */
    public java.time.Instant janelaDe(PeriodoMaisVendidos periodo) {
        return janela(periodo, ZonedDateTime.now(fuso)).de().toInstant();
    }

    public Faixas faixas(Janela janela, Long empresaId, CanalVenda canal) {
        Map<Integer, Total> horas = new TreeMap<>();
        Map<Integer, Total> dias = new TreeMap<>();
        if (canal == null || canal == CanalVenda.PDV) {
            // Agrupa por hora UTC no banco e converte aqui: CONVERT_TZ depende das tabelas de fuso do MySQL.
            consultar("SELECT DATE_FORMAT(v.data_hora_venda, '%Y-%m-%d %H') AS chave, " + PDV_SOMAS + PDV_ITENS, empresaId,
                    " GROUP BY chave", porHoraUtc(horas, dias), Timestamp.from(janela.de().toInstant()), Timestamp.from(janela.ate().toInstant()));
        }
        if (canal == null || canal == CanalVenda.LOJA) {
            consultarLoja("SELECT DATE_FORMAT(COALESCE(v.data_pagamento, v.data_criacao), '%Y-%m-%d %H') AS chave, " + LOJA_SOMAS,
                    empresaId, " GROUP BY chave", porHoraUtc(horas, dias),
                    Timestamp.from(janela.de().toInstant()), Timestamp.from(janela.ate().toInstant()));
        }
        if (canal == null || canal == CanalVenda.B2B) {
            consultar("SELECT v.data_venda AS chave, " + B2B_SOMAS + B2B_ITENS, empresaId, " GROUP BY chave",
                    rs -> dias.merge(rs.getObject("chave", LocalDate.class).getDayOfWeek().getValue(), total(rs), Total::mais),
                    janela.inicio(), janela.fim());
        }
        return new Faixas(emFaixas(horas), emFaixas(dias));
    }

    private RowCallbackHandler porHoraUtc(Map<Integer, Total> horas, Map<Integer, Total> dias) {
        return rs -> {
            ZonedDateTime local = LocalDateTime.parse(rs.getString("chave"), HORA_UTC).atZone(ZoneOffset.UTC)
                    .withZoneSameInstant(fuso);
            Total total = total(rs);
            horas.merge(local.getHour(), total, Total::mais);
            dias.merge(local.getDayOfWeek().getValue(), total, Total::mais);
        };
    }

    private void consultarLoja(String select, Long empresaId, String agrupamento, RowCallbackHandler leitor, Object de, Object ate) {
        if (empresaId == null) {
            loja.query(select + LOJA_ITENS + agrupamento, leitor, de, ate);
        } else {
            loja.query(select + LOJA_ITENS + " AND l.empresa_id = ?" + agrupamento, leitor, de, ate, empresaId);
        }
    }

    static Janela janela(PeriodoMaisVendidos periodo, ZonedDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        LocalDate inicio = switch (periodo) {
            case HOJE -> hoje;
            case SEMANA -> hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MES -> hoje.withDayOfMonth(1);
            case ANO -> hoje.withDayOfYear(1);
        };
        return new Janela(inicio.atStartOfDay(agora.getZone()), agora);
    }

    static Janela anterior(PeriodoMaisVendidos periodo, Janela atual) {
        return switch (periodo) {
            case HOJE -> new Janela(atual.de().minusDays(1), atual.ate().minusDays(1));
            case SEMANA -> new Janela(atual.de().minusWeeks(1), atual.ate().minusWeeks(1));
            case MES -> new Janela(atual.de().minusMonths(1), atual.ate().minusMonths(1));
            case ANO -> new Janela(atual.de().minusYears(1), atual.ate().minusYears(1));
        };
    }

    /** ALTA/QUEDA ordenam pela diferença em reais (percentual premiaria quem vendeu quase nada) e filtram o sentido. */
    static List<MaisVendidoItemResponse> montar(Map<Long, Total> atual, Map<Long, Total> anterior, Map<Long, BigDecimal> custos,
                                                OrdemMaisVendidos ordem) {
        Map<Long, Total> base = new HashMap<>(atual);
        anterior.keySet().forEach(id -> base.putIfAbsent(id, Total.ZERO));
        Comparator<MaisVendidoItemResponse> diferenca = Comparator.comparing(i -> i.valor().subtract(i.valorAnterior()));
        Comparator<MaisVendidoItemResponse> comparador = switch (ordem) {
            case FATURAMENTO -> Comparator.comparing(MaisVendidoItemResponse::valor).reversed();
            case QUANTIDADE -> Comparator.comparing(MaisVendidoItemResponse::quantidade).reversed();
            case ALTA -> diferenca.reversed();
            case QUEDA -> diferenca;
            case MARGEM -> Comparator.comparing(MaisVendidoItemResponse::margem, Comparator.nullsLast(Comparator.reverseOrder()));
        };
        List<MaisVendidoItemResponse> itens = new ArrayList<>();
        base.forEach((id, t) -> {
            Total antes = anterior.getOrDefault(id, Total.ZERO);
            int sentido = t.valor().compareTo(antes.valor());
            boolean fora = switch (ordem) {
                case ALTA -> sentido <= 0;
                case QUEDA -> sentido >= 0;
                default -> !atual.containsKey(id);
            };
            if (fora) {
                return;
            }
            BigDecimal custo = custos.get(id);
            BigDecimal margem = custo != null && atual.containsKey(id)
                    ? t.valor().subtract(custo.multiply(t.quantidade())).setScale(2, RoundingMode.HALF_UP) : null;
            itens.add(new MaisVendidoItemResponse(0, id, null, t.quantidade(), antes.quantidade(), t.valor(), antes.valor(),
                    percentual(t.valor().subtract(antes.valor()), antes.valor()), margem,
                    margem != null ? percentual(margem, t.valor()) : null));
        });
        itens.sort(comparador.thenComparing(MaisVendidoItemResponse::produtoId));
        List<MaisVendidoItemResponse> numerados = new ArrayList<>(itens.size());
        for (MaisVendidoItemResponse item : itens) {
            numerados.add(comPosicaoENome(item, numerados.size() + 1, null));
        }
        return numerados;
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal todo) {
        return todo.signum() == 0 ? null : parte.multiply(CEM).divide(todo, 2, RoundingMode.HALF_UP);
    }

    private static MaisVendidoItemResponse comPosicaoENome(MaisVendidoItemResponse i, int posicao, String nome) {
        return new MaisVendidoItemResponse(posicao, i.produtoId(), nome, i.quantidade(), i.quantidadeAnterior(), i.valor(),
                i.valorAnterior(), i.variacaoPercentual(), i.margem(), i.margemPercentual());
    }

    private List<MaisVendidoItemResponse> comNomes(List<MaisVendidoItemResponse> itens) {
        if (itens.isEmpty()) {
            return itens;
        }
        Map<Long, String> nomes = new HashMap<>();
        String marcadores = String.join(",", Collections.nCopies(itens.size(), "?"));
        cadastro.query("SELECT id, nome FROM produto WHERE id IN (" + marcadores + ")",
                (RowCallbackHandler) rs -> nomes.put(rs.getLong("id"), rs.getString("nome")),
                itens.stream().map(MaisVendidoItemResponse::produtoId).toArray());
        return itens.stream()
                .map(i -> comPosicaoENome(i, i.posicao(), nomes.getOrDefault(i.produtoId(), "Produto #" + i.produtoId())))
                .toList();
    }

    private Map<Long, Total> porProduto(Janela janela, Long empresaId, CanalVenda canal) {
        Map<Long, Total> resultado = new HashMap<>();
        RowCallbackHandler somar = rs -> resultado.merge(rs.getLong("produto_id"), total(rs), Total::mais);
        if (canal == null || canal == CanalVenda.PDV) {
            consultar("SELECT i.produto_id, " + PDV_SOMAS + PDV_ITENS, empresaId, " GROUP BY i.produto_id", somar,
                    Timestamp.from(janela.de().toInstant()), Timestamp.from(janela.ate().toInstant()));
        }
        if (canal == null || canal == CanalVenda.LOJA) {
            consultarLoja("SELECT vp.produto_erp_id AS produto_id, " + LOJA_SOMAS, empresaId, " GROUP BY vp.produto_erp_id", somar,
                    Timestamp.from(janela.de().toInstant()), Timestamp.from(janela.ate().toInstant()));
        }
        if (canal == null || canal == CanalVenda.B2B) {
            consultar("SELECT i.produto_id, " + B2B_SOMAS + B2B_ITENS, empresaId, " GROUP BY i.produto_id", somar,
                    janela.inicio(), janela.fim());
        }
        return resultado;
    }

    /** Custo médio ATUAL (ponderado pelo saldo dos depósitos da filial) — não é o custo histórico da venda. */
    private Map<Long, BigDecimal> custos(Long empresaId) {
        Map<Long, BigDecimal> custos = new HashMap<>();
        String filtro = empresaId != null ? " AND d.empresa_id = ?" : "";
        estoque.query("SELECT s.produto_id, COALESCE(SUM(GREATEST(s.quantidade, 0) * s.custo_medio_ponderado) "
                        + "/ NULLIF(SUM(GREATEST(s.quantidade, 0)), 0), AVG(s.custo_medio_ponderado)) AS custo "
                        + "FROM saldo_estoque s JOIN deposito d ON d.id = s.deposito_id "
                        + "WHERE s.custo_medio_ponderado > 0" + filtro + " GROUP BY s.produto_id",
                (RowCallbackHandler) rs -> custos.put(rs.getLong("produto_id"), rs.getBigDecimal("custo")),
                empresaId != null ? new Object[] {empresaId} : new Object[0]);
        return custos;
    }

    private void consultar(String sql, Long empresaId, String agrupamento, RowCallbackHandler leitor, Object de, Object ate) {
        if (empresaId == null) {
            vendas.query(sql + agrupamento, leitor, de, ate);
        } else {
            vendas.query(sql + " AND v.empresa_id = ?" + agrupamento, leitor, de, ate, empresaId);
        }
    }

    private static Total total(ResultSet rs) throws SQLException {
        BigDecimal quantidade = rs.getBigDecimal("quantidade");
        BigDecimal valor = rs.getBigDecimal("valor");
        return new Total(quantidade != null ? quantidade : BigDecimal.ZERO, valor != null ? valor : BigDecimal.ZERO);
    }

    private static BigDecimal soma(Map<Long, Total> totais) {
        return totais.values().stream().map(Total::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<VendaFaixaResponse> emFaixas(Map<Integer, Total> mapa) {
        return mapa.entrySet().stream()
                .map(e -> new VendaFaixaResponse(e.getKey(), e.getValue().quantidade(), e.getValue().valor())).toList();
    }
}
