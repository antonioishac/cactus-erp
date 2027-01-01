package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.entity.FaturamentoDimensaoDiario;
import br.com.cactusdigital.erp.bi.entity.ProdutoDim;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.ProdutoDimRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ETL do cubo {@code faturamento_dimensao_diario}: faturamento por vendedor, produto e forma de
 * pagamento, lido direto do schema do vendas-service (JDBC somente-leitura, mesmo critério de
 * {@link EtlService#gerarFaturamentoDiario}: B2B {@code CONFIRMADA} por {@code data_venda}; PDV
 * {@code FECHADA} pelo dia LOCAL da loja). Recalcula a janela inteira e é idempotente.
 * <p>
 * Origem de cada eixo: VENDEDOR = {@code venda_cabecalho.vendedor_id} (B2B) ou operador de caixa (PDV);
 * a loja online entra em PRODUTO e FORMA_PAGAMENTO; PRODUTO = {@code venda_item}/{@code venda_pdv_item} (PDV: sem itens cancelados e
 * líquido de devolução); FORMA_PAGAMENTO = condição de pagamento da venda B2B e
 * {@code venda_pdv_pagamento} (não estornado) no PDV. Nomes denormalizados na gravação.
 */
@Service
@RequiredArgsConstructor
public class FaturamentoDimensaoEtlService {

    private static final String B2B = "B2B";
    private static final String PDV = "PDV";
    private static final String LOJA = FaturamentoLojaColetor.CANAL;
    private static final String PEDIDO_PAGO = """
            l.empresa_id IS NOT NULL AND p.situacao IN ('PAGO', 'EM_SEPARACAO', 'ENVIADO', 'ENTREGUE', 'DEVOLVIDO')
            AND COALESCE(p.data_pagamento, p.data_criacao) >= ? AND COALESCE(p.data_pagamento, p.data_criacao) < ?
            """;
    private static final String FILTRO_B2B = "situacao = 'CONFIRMADA' AND data_venda BETWEEN ? AND ?";

    private final JdbcTemplate cadastroJdbcTemplate;
    private final JdbcTemplate vendasJdbcTemplate;
    private final JdbcTemplate lojaJdbcTemplate;
    private final CustoVendaColetor custoVendaColetor;
    private final ProdutoDimRepository produtoDimRepository;
    private final FaturamentoDimensaoDiarioRepository repository;

    @Value("${cactus.bi.faturamento.fuso-horario:America/Sao_Paulo}")
    private String fusoHorario;

    @Transactional
    public void gerar(LocalDate inicio, LocalDate fim) {
        Map<Chave, Linha> acumulado = new LinkedHashMap<>();
        ZoneId fuso = ZoneId.of(fusoHorario);
        Timestamp deTs = Timestamp.from(inicio.atStartOfDay(fuso).toInstant());
        Timestamp ateTs = Timestamp.from(fim.plusDays(1).atStartOfDay(fuso).toInstant());

        coletarVendedorB2b(acumulado, inicio, fim);
        coletarProdutoB2b(acumulado, inicio, fim);
        coletarProdutoPdv(acumulado, fuso, deTs, ateTs);
        coletarFormaB2b(acumulado, inicio, fim);
        coletarFormaPdv(acumulado, fuso, deTs, ateTs);
        coletarVendedorPdv(acumulado, fuso, deTs, ateTs);
        coletarProdutoLoja(acumulado, fuso, deTs, ateTs);
        coletarFormaLoja(acumulado, fuso, deTs, ateTs);

        custear(acumulado, custoVendaColetor.coletar(inicio, fim, fuso), inicio, fim, fuso, deTs, ateTs);
        resolverNomes(acumulado);

        List<FaturamentoDimensaoDiario> linhas = acumulado.entrySet().stream()
                .<FaturamentoDimensaoDiario>map(e -> FaturamentoDimensaoDiario.builder()
                        .dataReferencia(e.getKey().dia()).empresaId(e.getKey().empresaId()).canal(e.getKey().canal())
                        .dimensao(e.getKey().dimensao()).chave(e.getKey().chave())
                        .nome(truncar(e.getValue().nome))
                        .quantidadeVendas(e.getValue().quantidadeVendas).quantidadeItens(e.getValue().quantidadeItens)
                        .valor(e.getValue().valor)
                        .custo(e.getValue().custo).valorCusteado(e.getValue().valorCusteado).build())
                .toList();
        repository.deleteByPeriodo(inicio, fim);
        repository.saveAll(linhas);
    }

    // ------------------------------------------------------------------------------ B2B

    private void coletarVendedorB2b(Map<Chave, Linha> acumulado, LocalDate inicio, LocalDate fim) {
        vendasJdbcTemplate.query(
                "SELECT data_venda, empresa_id, vendedor_id, COUNT(*) AS quantidade, SUM(valor_total) AS valor "
                        + "FROM venda_cabecalho WHERE " + FILTRO_B2B + " GROUP BY data_venda, empresa_id, vendedor_id",
                (RowCallbackHandler) rs -> somar(acumulado, new Chave(dia(rs), rs.getLong("empresa_id"), B2B,
                        DimensaoFaturamento.VENDEDOR, String.valueOf(rs.getLong("vendedor_id"))),
                        null, rs.getInt("quantidade"), BigDecimal.ZERO, rs.getBigDecimal("valor")),
                inicio, fim);
    }

    private void coletarProdutoB2b(Map<Chave, Linha> acumulado, LocalDate inicio, LocalDate fim) {
        vendasJdbcTemplate.query(
                """
                SELECT c.data_venda, c.empresa_id, i.produto_id, COUNT(DISTINCT c.id) AS quantidade,
                       SUM(i.quantidade) AS itens, SUM(COALESCE(i.valor_total, i.quantidade * i.valor_unitario)) AS valor
                FROM venda_cabecalho c JOIN venda_item i ON i.venda_id = c.id
                WHERE c.situacao = 'CONFIRMADA' AND c.data_venda BETWEEN ? AND ?
                GROUP BY c.data_venda, c.empresa_id, i.produto_id
                """,
                (RowCallbackHandler) rs -> somar(acumulado, new Chave(dia(rs), rs.getLong("empresa_id"), B2B,
                        DimensaoFaturamento.PRODUTO, String.valueOf(rs.getLong("produto_id"))),
                        null, rs.getInt("quantidade"), rs.getBigDecimal("itens"), rs.getBigDecimal("valor")),
                inicio, fim);
    }

    private void coletarFormaB2b(Map<Chave, Linha> acumulado, LocalDate inicio, LocalDate fim) {
        vendasJdbcTemplate.query(
                """
                SELECT c.data_venda, c.empresa_id, c.condicoes_pagamento_id, p.nome AS nome,
                       COUNT(*) AS quantidade, SUM(c.valor_total) AS valor
                FROM venda_cabecalho c JOIN venda_condicoes_pagamento p ON p.id = c.condicoes_pagamento_id
                WHERE c.situacao = 'CONFIRMADA' AND c.data_venda BETWEEN ? AND ?
                GROUP BY c.data_venda, c.empresa_id, c.condicoes_pagamento_id, p.nome
                """,
                (RowCallbackHandler) rs -> somar(acumulado, new Chave(dia(rs), rs.getLong("empresa_id"), B2B,
                        DimensaoFaturamento.FORMA_PAGAMENTO, "COND-" + rs.getLong("condicoes_pagamento_id")),
                        rs.getString("nome"), rs.getInt("quantidade"), BigDecimal.ZERO, rs.getBigDecimal("valor")),
                inicio, fim);
    }

    // ------------------------------------------------------------------------------ PDV

    private void coletarProdutoPdv(Map<Chave, Linha> acumulado, ZoneId fuso, Timestamp de, Timestamp ate) {
        vendasJdbcTemplate.query(
                """
                SELECT v.empresa_id, v.data_hora_venda, i.produto_id, i.quantidade - i.quantidade_devolvida AS itens,
                       i.valor_total - COALESCE((SELECT SUM(d.valor_devolvido) FROM venda_pdv_devolucao d
                                                 WHERE d.venda_pdv_item_id = i.id), 0) AS valor
                FROM venda_pdv v JOIN venda_pdv_item i ON i.venda_pdv_id = v.id
                WHERE v.situacao = 'FECHADA' AND i.cancelado = 0 AND v.data_hora_venda >= ? AND v.data_hora_venda < ?
                """,
                (RowCallbackHandler) rs -> somar(acumulado, new Chave(diaLocal(rs, fuso), rs.getLong("empresa_id"), PDV,
                        DimensaoFaturamento.PRODUTO, String.valueOf(rs.getLong("produto_id"))),
                        null, 1, rs.getBigDecimal("itens"), rs.getBigDecimal("valor")),
                de, ate);
    }

    private void coletarFormaPdv(Map<Chave, Linha> acumulado, ZoneId fuso, Timestamp de, Timestamp ate) {
        vendasJdbcTemplate.query(
                """
                SELECT v.empresa_id, v.data_hora_venda, p.forma_pagamento_id, p.codigo_pagamento_nfce,
                       p.descricao, p.valor
                FROM venda_pdv v JOIN venda_pdv_pagamento p ON p.venda_pdv_id = v.id
                WHERE v.situacao = 'FECHADA' AND p.estornado = 0 AND v.data_hora_venda >= ? AND v.data_hora_venda < ?
                """,
                (RowCallbackHandler) rs -> {
                    long formaId = rs.getLong("forma_pagamento_id");
                    String chave = rs.wasNull() ? "TPAG-" + rs.getString("codigo_pagamento_nfce") : "FP-" + formaId;
                    somar(acumulado, new Chave(diaLocal(rs, fuso), rs.getLong("empresa_id"), PDV,
                            DimensaoFaturamento.FORMA_PAGAMENTO, chave),
                            rs.getString("descricao"), 1, BigDecimal.ZERO, rs.getBigDecimal("valor"));
                },
                de, ate);
    }

    /** No balcão o vendedor é o operador de caixa que registrou a venda (líquido de devolução). */
    private void coletarVendedorPdv(Map<Chave, Linha> acumulado, ZoneId fuso, Timestamp de, Timestamp ate) {
        vendasJdbcTemplate.query(
                """
                SELECT v.empresa_id, v.data_hora_venda, v.pdv_operador_id, v.pdv_operador_nome AS nome,
                       v.valor_final - COALESCE((SELECT SUM(d.valor_devolvido) FROM venda_pdv_item i JOIN venda_pdv_devolucao d ON d.venda_pdv_item_id = i.id
                                                 WHERE i.venda_pdv_id = v.id), 0) AS valor
                FROM venda_pdv v
                WHERE v.situacao = 'FECHADA' AND v.pdv_operador_id IS NOT NULL
                  AND v.data_hora_venda >= ? AND v.data_hora_venda < ?
                """,
                (RowCallbackHandler) rs -> {
                    long empresaId = rs.getLong("empresa_id");
                    long operador = rs.getLong("pdv_operador_id");
                    String nome = rs.getString("nome");
                    somar(acumulado, new Chave(diaLocal(rs, fuso), empresaId, PDV, DimensaoFaturamento.VENDEDOR,
                                    "OP-" + empresaId + "-" + operador),
                            nome != null ? nome : "Operador de caixa #" + operador, 1, BigDecimal.ZERO, rs.getBigDecimal("valor"));
                },
                de, ate);
    }

    // ------------------------------------------------------------------------------ Loja online/app

    private void coletarProdutoLoja(Map<Chave, Linha> acumulado, ZoneId fuso, Timestamp de, Timestamp ate) {
        lojaJdbcTemplate.query(
                """
                SELECT t.empresa_id, t.data_venda, t.produto_erp_id, t.variante_id, t.nome, t.quantidade - t.devolvida AS itens,
                       (t.quantidade - t.devolvida) * t.preco_unitario AS valor
                FROM (SELECT l.empresa_id, COALESCE(p.data_pagamento, p.data_criacao) AS data_venda, vp.produto_erp_id,
                             i.variante_produto_loja_id AS variante_id, i.nome_snapshot AS nome, i.quantidade, i.preco_unitario,
                             COALESCE((SELECT SUM(di.quantidade) FROM devolucao d JOIN devolucao_item di ON di.devolucao_id = d.id
                                       WHERE di.item_pedido_id = i.id AND d.situacao = 'CONCLUIDA'), 0) AS devolvida
                      FROM pedido p JOIN loja l ON l.id = p.loja_id JOIN item_pedido i ON i.pedido_id = p.id
                      LEFT JOIN variante_produto_loja vp ON vp.id = i.variante_produto_loja_id
                      WHERE
                """ + PEDIDO_PAGO + ") t",
                (RowCallbackHandler) rs -> {
                    long produtoId = rs.getLong("produto_erp_id");
                    boolean semErp = rs.wasNull();
                    String chave = semErp ? "V-" + rs.getLong("variante_id") : String.valueOf(produtoId);
                    somar(acumulado, new Chave(diaLocal(rs, "data_venda", fuso), rs.getLong("empresa_id"), LOJA,
                                    DimensaoFaturamento.PRODUTO, chave),
                            semErp ? rs.getString("nome") : null, 1, rs.getBigDecimal("itens"), rs.getBigDecimal("valor"));
                },
                de, ate);
    }

    private void coletarFormaLoja(Map<Chave, Linha> acumulado, ZoneId fuso, Timestamp de, Timestamp ate) {
        lojaJdbcTemplate.query(
                """
                SELECT l.empresa_id, COALESCE(p.data_pagamento, p.data_criacao) AS data_venda, p.forma_pagamento, p.valor_total
                       - COALESCE((SELECT SUM(di.quantidade * ip.preco_unitario) FROM devolucao d
                                   JOIN devolucao_item di ON di.devolucao_id = d.id
                                   JOIN item_pedido ip ON ip.id = di.item_pedido_id
                                   WHERE d.pedido_id = p.id AND d.situacao = 'CONCLUIDA'), 0) AS valor
                FROM pedido p JOIN loja l ON l.id = p.loja_id
                WHERE
                """ + PEDIDO_PAGO,
                (RowCallbackHandler) rs -> {
                    String forma = rs.getString("forma_pagamento");
                    somar(acumulado, new Chave(diaLocal(rs, "data_venda", fuso), rs.getLong("empresa_id"), LOJA,
                                    DimensaoFaturamento.FORMA_PAGAMENTO, "LOJA-" + forma),
                            "Loja: " + forma, 1, BigDecimal.ZERO, rs.getBigDecimal("valor").max(BigDecimal.ZERO));
                },
                de, ate);
    }

    // ------------------------------------------------------------------------------ custo (margem)

    /** Produto custeia a própria linha; vendedor soma o custo dos itens das vendas dele. */
    private void custear(Map<Chave, Linha> acumulado, CustoVendaColetor.Custos custos, LocalDate inicio, LocalDate fim,
                         ZoneId fuso, Timestamp de, Timestamp ate) {
        acumulado.forEach((chave, linha) -> {
            if (chave.dimensao() == DimensaoFaturamento.PRODUTO && !chave.chave().startsWith("V-")) {
                linha.custear(custos.unitario(chave.empresaId(), Long.parseLong(chave.chave()), chave.dia()),
                        linha.quantidadeItens, linha.valor);
            }
        });
        vendasJdbcTemplate.query(
                """
                SELECT c.data_venda, c.empresa_id, c.vendedor_id, i.produto_id, SUM(i.quantidade) AS itens,
                       SUM(COALESCE(i.valor_total, i.quantidade * i.valor_unitario)) AS valor
                FROM venda_item i JOIN venda_cabecalho c ON c.id = i.venda_id
                WHERE c.situacao = 'CONFIRMADA' AND c.data_venda BETWEEN ? AND ?
                GROUP BY c.data_venda, c.empresa_id, c.vendedor_id, i.produto_id
                """,
                (RowCallbackHandler) rs -> custearVendedor(acumulado, custos, new Chave(dia(rs), rs.getLong("empresa_id"), B2B,
                        DimensaoFaturamento.VENDEDOR, String.valueOf(rs.getLong("vendedor_id"))), rs),
                inicio, fim);
        vendasJdbcTemplate.query(
                """
                SELECT v.empresa_id, v.data_hora_venda, v.pdv_operador_id, i.produto_id,
                       i.quantidade - i.quantidade_devolvida AS itens,
                       i.valor_total - COALESCE((SELECT SUM(d.valor_devolvido) FROM venda_pdv_devolucao d
                                                 WHERE d.venda_pdv_item_id = i.id), 0) AS valor
                FROM venda_pdv_item i JOIN venda_pdv v ON v.id = i.venda_pdv_id
                WHERE v.situacao = 'FECHADA' AND i.cancelado = 0 AND v.pdv_operador_id IS NOT NULL
                  AND v.data_hora_venda >= ? AND v.data_hora_venda < ?
                """,
                (RowCallbackHandler) rs -> {
                    long empresaId = rs.getLong("empresa_id");
                    custearVendedor(acumulado, custos, new Chave(diaLocal(rs, fuso), empresaId, PDV, DimensaoFaturamento.VENDEDOR,
                            "OP-" + empresaId + "-" + rs.getLong("pdv_operador_id")), rs);
                },
                de, ate);
    }

    private static void custearVendedor(Map<Chave, Linha> acumulado, CustoVendaColetor.Custos custos, Chave chave,
                                        ResultSet rs) throws SQLException {
        Linha linha = acumulado.get(chave);
        if (linha != null) {
            linha.custear(custos.unitario(chave.empresaId(), rs.getLong("produto_id"), chave.dia()),
                    rs.getBigDecimal("itens"), rs.getBigDecimal("valor"));
        }
    }

    // ------------------------------------------------------------------------- nomes / util

    /** Nomes só do que apareceu na janela; forma de pagamento sem cadastro mantém a descrição do próprio fato. */
    private void resolverNomes(Map<Chave, Linha> acumulado) {
        Map<Long, String> vendedores = null;
        Map<Long, String> produtos = null;
        Map<Long, String> formas = null;
        for (Map.Entry<Chave, Linha> entrada : acumulado.entrySet()) {
            Chave chave = entrada.getKey();
            Linha linha = entrada.getValue();
            switch (chave.dimensao()) {
                case VENDEDOR -> {
                    if (chave.chave().startsWith("OP-")) {
                        continue;
                    }
                    vendedores = vendedores != null ? vendedores : nomesVendedor();
                    linha.nome = vendedores.getOrDefault(Long.valueOf(chave.chave()), "Vendedor #" + chave.chave());
                }
                case PRODUTO -> {
                    if (chave.chave().startsWith("V-")) {
                        continue;
                    }
                    produtos = produtos != null ? produtos : nomesProduto(acumulado);
                    linha.nome = produtos.getOrDefault(Long.valueOf(chave.chave()), "Produto #" + chave.chave());
                }
                case FORMA_PAGAMENTO -> {
                    if (chave.chave().startsWith("FP-")) {
                        formas = formas != null ? formas : nomesFormaPagamento();
                        linha.nome = formas.getOrDefault(Long.valueOf(chave.chave().substring(3)), linha.nome);
                    }
                    if (linha.nome == null) {
                        linha.nome = chave.chave();
                    }
                }
            }
        }
    }

    private Map<Long, String> nomesVendedor() {
        Map<Long, Long> colaboradorPorVendedor = new HashMap<>();
        vendasJdbcTemplate.query("SELECT id, colaborador_id FROM vendedor",
                (RowCallbackHandler) rs -> colaboradorPorVendedor.put(rs.getLong("id"), rs.getLong("colaborador_id")));
        Map<Long, String> nomePorColaborador = new HashMap<>();
        cadastroJdbcTemplate.query("SELECT c.id, p.nome FROM colaborador c JOIN pessoa p ON p.id = c.pessoa_id",
                (RowCallbackHandler) rs -> nomePorColaborador.put(rs.getLong("id"), rs.getString("nome")));
        Map<Long, String> resultado = new HashMap<>();
        colaboradorPorVendedor.forEach((vendedorId, colaboradorId) -> {
            String nome = nomePorColaborador.get(colaboradorId);
            if (nome != null) {
                resultado.put(vendedorId, nome);
            }
        });
        return resultado;
    }

    private Map<Long, String> nomesProduto(Map<Chave, Linha> acumulado) {
        List<Long> ids = acumulado.keySet().stream()
                .filter(c -> c.dimensao() == DimensaoFaturamento.PRODUTO && !c.chave().startsWith("V-"))
                .map(c -> Long.valueOf(c.chave())).distinct().toList();
        Map<Long, String> nomes = produtoDimRepository.findByProdutoIdIn(ids).stream()
                .collect(Collectors.toMap(ProdutoDim::getProdutoId, ProdutoDim::getNome, (a, b) -> a, HashMap::new));
        // produto cadastrado hoje ainda não está na dimensão (carga noturna)
        List<Long> novos = ids.stream().filter(id -> !nomes.containsKey(id)).toList();
        if (!novos.isEmpty()) {
            cadastroJdbcTemplate.query("SELECT id, nome FROM produto WHERE id IN ("
                            + novos.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")",
                    (RowCallbackHandler) rs -> nomes.put(rs.getLong("id"), rs.getString("nome")));
        }
        return nomes;
    }

    private Map<Long, String> nomesFormaPagamento() {
        Map<Long, String> resultado = new HashMap<>();
        cadastroJdbcTemplate.query("SELECT id, descricao FROM forma_pagamento",
                (RowCallbackHandler) rs -> resultado.put(rs.getLong("id"), rs.getString("descricao")));
        return resultado;
    }

    private static void somar(Map<Chave, Linha> acumulado, Chave chave, String nome, int vendas, BigDecimal itens, BigDecimal valor) {
        Linha linha = acumulado.computeIfAbsent(chave, c -> new Linha(nome));
        linha.quantidadeVendas += vendas;
        linha.quantidadeItens = linha.quantidadeItens.add(itens != null ? itens : BigDecimal.ZERO);
        linha.valor = linha.valor.add(valor != null ? valor : BigDecimal.ZERO);
    }

    private static LocalDate dia(ResultSet rs) throws SQLException {
        return rs.getObject("data_venda", LocalDate.class);
    }

    private static LocalDate diaLocal(ResultSet rs, ZoneId fuso) throws SQLException {
        return diaLocal(rs, "data_hora_venda", fuso);
    }

    private static LocalDate diaLocal(ResultSet rs, String coluna, ZoneId fuso) throws SQLException {
        return rs.getTimestamp(coluna).toInstant().atZone(fuso).toLocalDate();
    }

    private static String truncar(String nome) {
        return nome != null && nome.length() > 150 ? nome.substring(0, 150) : nome;
    }

    private record Chave(LocalDate dia, Long empresaId, String canal, DimensaoFaturamento dimensao, String chave) {
    }

    private static final class Linha {
        private String nome;
        private int quantidadeVendas;
        private BigDecimal quantidadeItens = BigDecimal.ZERO;
        private BigDecimal valor = BigDecimal.ZERO;
        private BigDecimal custo;
        private BigDecimal valorCusteado;

        private Linha(String nome) {
            this.nome = nome;
        }

        private void custear(BigDecimal unitario, BigDecimal quantidade, BigDecimal valorDosItens) {
            if (unitario == null || quantidade == null || valorDosItens == null) {
                return;
            }
            BigDecimal total = unitario.multiply(quantidade).setScale(6, RoundingMode.HALF_UP);
            custo = custo == null ? total : custo.add(total);
            valorCusteado = valorCusteado == null ? valorDosItens : valorCusteado.add(valorDosItens);
        }
    }
}
