package br.com.cactusdigital.erp.bi.service;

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
 * Origem de cada eixo: VENDEDOR = {@code venda_cabecalho.vendedor_id} (só B2B — o PDV de balcão não
 * tem vendedor); PRODUTO = {@code venda_item}/{@code venda_pdv_item} (PDV: sem itens cancelados e
 * líquido de devolução); FORMA_PAGAMENTO = condição de pagamento da venda B2B e
 * {@code venda_pdv_pagamento} (não estornado) no PDV. Nomes denormalizados na gravação.
 */
@Service
@RequiredArgsConstructor
public class FaturamentoDimensaoEtlService {

    private static final String B2B = "B2B";
    private static final String PDV = "PDV";
    private static final String FILTRO_B2B = "situacao = 'CONFIRMADA' AND data_venda BETWEEN ? AND ?";

    private final JdbcTemplate cadastroJdbcTemplate;
    private final JdbcTemplate vendasJdbcTemplate;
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

        resolverNomes(acumulado);

        List<FaturamentoDimensaoDiario> linhas = acumulado.entrySet().stream()
                .<FaturamentoDimensaoDiario>map(e -> FaturamentoDimensaoDiario.builder()
                        .dataReferencia(e.getKey().dia()).empresaId(e.getKey().empresaId()).canal(e.getKey().canal())
                        .dimensao(e.getKey().dimensao()).chave(e.getKey().chave())
                        .nome(truncar(e.getValue().nome))
                        .quantidadeVendas(e.getValue().quantidadeVendas).quantidadeItens(e.getValue().quantidadeItens)
                        .valor(e.getValue().valor).build())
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
                    vendedores = vendedores != null ? vendedores : nomesVendedor();
                    linha.nome = vendedores.getOrDefault(Long.valueOf(chave.chave()), "Vendedor #" + chave.chave());
                }
                case PRODUTO -> {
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
                .filter(c -> c.dimensao() == DimensaoFaturamento.PRODUTO)
                .map(c -> Long.valueOf(c.chave())).distinct().toList();
        return produtoDimRepository.findByProdutoIdIn(ids).stream()
                .collect(Collectors.toMap(ProdutoDim::getProdutoId, ProdutoDim::getNome, (a, b) -> a));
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
        return rs.getTimestamp("data_hora_venda").toInstant().atZone(fuso).toLocalDate();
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

        private Linha(String nome) {
            this.nome = nome;
        }
    }
}
