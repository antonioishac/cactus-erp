package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/** Agregações por produto, somando todos os depósitos de uma empresa (tudo resolvido no banco). */
public interface InsightsEstoqueRepository extends Repository<EstoqueMovimento, Long> {

    /**
     * Consumo líquido desde {@code inicio}: saídas (menos as que só desfazem uma compra), descontando
     * devoluções e estornos de venda. Cada linha: {@code [produtoId, quantidade]}.
     */
    @Query("""
            SELECT m.produtoId, SUM(CASE WHEN m.tipoMovimento = :saida THEN m.quantidade ELSE -m.quantidade END)
            FROM EstoqueMovimento m
            WHERE m.deposito.empresaId = :empresaId AND m.dataMovimento >= :inicio
              AND ((m.tipoMovimento = :saida AND m.origemTipo <> :estornoCompra AND m.origemTipo <> br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque.DEVOLUCAO_COMPRA)
                   OR m.tipoMovimento = :devolucao OR m.origemTipo IN :estornosVenda)
            GROUP BY m.produtoId
            """)
    List<Object[]> consumo(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio,
            @Param("saida") TipoMovimentoEstoque saida, @Param("devolucao") TipoMovimentoEstoque devolucao,
            @Param("estornoCompra") OrigemMovimentoEstoque estornoCompra,
            @Param("estornosVenda") List<OrigemMovimentoEstoque> estornosVenda);

    /** O mesmo consumo líquido, por hora. Cada linha: {@code [produtoId, instanteNaHora, quantidade]}. */
    @Query("""
            SELECT m.produtoId, MIN(m.dataMovimento),
                   SUM(CASE WHEN m.tipoMovimento = :saida THEN m.quantidade ELSE -m.quantidade END)
            FROM EstoqueMovimento m
            WHERE m.deposito.empresaId = :empresaId AND m.dataMovimento >= :inicio
              AND ((m.tipoMovimento = :saida AND m.origemTipo <> :estornoCompra AND m.origemTipo <> br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque.DEVOLUCAO_COMPRA)
                   OR m.tipoMovimento = :devolucao OR m.origemTipo IN :estornosVenda)
            GROUP BY m.produtoId, cast(m.dataMovimento as LocalDate), extract(hour from m.dataMovimento)
            """)
    List<Object[]> consumoPorHora(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio,
            @Param("saida") TipoMovimentoEstoque saida, @Param("devolucao") TipoMovimentoEstoque devolucao,
            @Param("estornoCompra") OrigemMovimentoEstoque estornoCompra,
            @Param("estornosVenda") List<OrigemMovimentoEstoque> estornosVenda);

    /** Quanto o saldo físico mudou, por hora. Cada linha: {@code [produtoId, instanteNaHora, variacao]}. */
    @Query("""
            SELECT m.produtoId, MIN(m.dataMovimento), SUM(m.quantidadeNova - m.quantidadeAnterior)
            FROM EstoqueMovimento m
            WHERE m.deposito.empresaId = :empresaId AND m.dataMovimento >= :inicio
            GROUP BY m.produtoId, cast(m.dataMovimento as LocalDate), extract(hour from m.dataMovimento)
            """)
    List<Object[]> variacaoPorHora(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio);

    /** Cada linha: {@code [produtoId, primeiroMovimento, ultimaSaida]}. */
    @Query("""
            SELECT m.produtoId, MIN(m.dataMovimento),
                   MAX(CASE WHEN m.tipoMovimento = :saida AND m.origemTipo <> :estornoCompra AND m.origemTipo <> br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque.DEVOLUCAO_COMPRA THEN m.dataMovimento ELSE NULL END)
            FROM EstoqueMovimento m
            WHERE m.deposito.empresaId = :empresaId
            GROUP BY m.produtoId
            """)
    List<Object[]> historico(@Param("empresaId") Long empresaId, @Param("saida") TipoMovimentoEstoque saida,
            @Param("estornoCompra") OrigemMovimentoEstoque estornoCompra);

    /**
     * Ajustes e perdas desde {@code inicio}, sem os descartes de saldo bloqueado (perda já conhecida). Cada linha:
     * {@code [produtoId, depositoId, depositoNome, tipo, direcao, quantidade, custoUnitario, dataMovimento]}.
     */
    @Query("""
            SELECT m.produtoId, d.id, d.nome, m.tipoMovimento, m.direcaoAjuste, m.quantidade,
                   COALESCE(m.custoUnitario, s.custoMedioPonderado), m.dataMovimento
            FROM EstoqueMovimento m JOIN m.deposito d
            LEFT JOIN SaldoEstoque s ON s.produtoId = m.produtoId AND s.deposito = d
            WHERE d.empresaId = :empresaId AND m.dataMovimento >= :inicio
              AND m.tipoMovimento IN :tipos AND m.origemTipo <> :descarte
            """)
    List<Object[]> ajustesEPerdas(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio,
            @Param("tipos") List<TipoMovimentoEstoque> tipos, @Param("descarte") OrigemMovimentoEstoque descarte);

    @Query("""
            SELECT new br.com.cactusdigital.erp.estoque.dto.EstoqueNegativoResponse(s.produtoId, '', s.deposito.nome, s.quantidade)
            FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId AND s.quantidade < 0
            ORDER BY s.quantidade
            """)
    List<br.com.cactusdigital.erp.estoque.dto.EstoqueNegativoResponse> negativos(@Param("empresaId") Long empresaId);

    /** Cada linha: {@code [produtoId, disponivel, quantidade, valorAoCustoMedio]}. */
    @Query("""
            SELECT s.produtoId, SUM(s.quantidade - s.quantidadeReservada - s.quantidadeBloqueada), SUM(s.quantidade),
                   SUM(s.quantidade * s.custoMedioPonderado)
            FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId
            GROUP BY s.produtoId
            """)
    List<Object[]> saldos(@Param("empresaId") Long empresaId);

    /**
     * Lotes com saldo e validade até {@code limite} (inclui vencidos). Cada linha:
     * {@code [loteId, codigo, produtoId, depositoId, depositoNome, dataValidade, quantidade, valorAoCustoMedio]}.
     */
    @Query(value = """
            SELECT l.id, l.codigo, sl.produtoId, d.id, d.nome, l.dataValidade, sl.quantidade,
                   sl.quantidade * COALESCE(s.custoMedioPonderado, 0)
            FROM SaldoEstoqueLote sl JOIN sl.lote l JOIN sl.deposito d
            LEFT JOIN SaldoEstoque s ON s.produtoId = sl.produtoId AND s.deposito = d
            WHERE d.empresaId = :empresaId AND sl.quantidade > 0 AND l.dataValidade <= :limite
            ORDER BY l.dataValidade, l.id, d.id
            """, countQuery = """
            SELECT COUNT(sl) FROM SaldoEstoqueLote sl
            WHERE sl.deposito.empresaId = :empresaId AND sl.quantidade > 0 AND sl.lote.dataValidade <= :limite
            """)
    org.springframework.data.domain.Page<Object[]> lotesAVencer(@Param("empresaId") Long empresaId,
            @Param("limite") java.time.LocalDate limite, org.springframework.data.domain.Pageable pageable);

    /** Depósitos da empresa sem disponível de um produto. Cada linha: {@code [produtoId, depositoId]}. */
    @Query("""
            SELECT s.produtoId, s.deposito.id FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId
              AND s.quantidade - s.quantidadeReservada - s.quantidadeBloqueada <= 0
            """)
    List<Object[]> depositosSemSaldo(@Param("empresaId") Long empresaId);
}
