package br.com.cactusdigital.erp.estoque.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaldoEstoqueRepository extends JpaRepository<SaldoEstoque, Long> {

    /**
     * Produtos da empresa cujo saldo em algum depósito mudou a partir de {@code desde} (inclusive;
     * {@code null} = todos), já somados entre depósitos, do mais antigo para o mais novo. Cada linha:
     * {@code [produtoId, somaQuantidade, somaQuantidadeReservada, maiorDataAtualizacao, somaQuantidadeBloqueada]}.
     */
    @Query("""
            SELECT s.produtoId, SUM(s.quantidade), SUM(s.quantidadeReservada), MAX(s.dataAtualizacao), SUM(s.quantidadeBloqueada)
            FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId AND s.produtoId NOT IN :excluidos
            GROUP BY s.produtoId
            HAVING :desde IS NULL OR MAX(s.dataAtualizacao) >= :desde
            ORDER BY MAX(s.dataAtualizacao), s.produtoId
            """)
    List<Object[]> produtosComSaldoAlterado(@Param("empresaId") Long empresaId, @Param("desde") java.time.Instant desde,
                                            @Param("excluidos") java.util.Collection<Long> excluidos, Pageable pageable);

    /** Por produto: {@code [produtoId, disponível, maiorDataAtualizacao]}; {@code depositoId} nulo = todos da empresa. */
    @Query("""
            SELECT s.produtoId, SUM(s.quantidade - s.quantidadeReservada - s.quantidadeBloqueada), MAX(s.dataAtualizacao)
            FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId AND (:depositoId IS NULL OR s.deposito.id = :depositoId)
            AND s.produtoId IN :produtoIds
            GROUP BY s.produtoId
            """)
    List<Object[]> disponiveis(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId,
                               @Param("produtoIds") java.util.Collection<Long> produtoIds);

    /**
     * Soma o saldo de cada produto em todos os depósitos de uma empresa — usado pelo
     * {@code sincronizacao-service} (Fase 6) pra compor o pull de produto pro PDV, que
     * enxerga um total por loja, não por depósito. Cada linha do resultado:
     * {@code [produtoId, somaQuantidade, somaQuantidadeReservada, somaQuantidadeBloqueada]}.
     */
    @Query("""
            SELECT s.produtoId, SUM(s.quantidade), SUM(s.quantidadeReservada), SUM(s.quantidadeBloqueada)
            FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId AND s.produtoId IN :produtoIds
            GROUP BY s.produtoId
            """)
    List<Object[]> agregarPorEmpresaEProdutos(@Param("empresaId") Long empresaId, @Param("produtoIds") List<Long> produtoIds);

    @Query("""
            SELECT s FROM SaldoEstoque s
            WHERE s.deposito.empresaId = :empresaId AND s.produtoId IN :produtoIds AND s.custoMedioPonderado > 0
            """)
    List<SaldoEstoque> comCusto(@Param("empresaId") Long empresaId, @Param("produtoIds") List<Long> produtoIds);

    @Query("""
            SELECT s FROM SaldoEstoque s JOIN FETCH s.deposito d
            WHERE s.produtoId = :produtoId AND d.empresaId IN :empresaIds
            ORDER BY d.empresaId, d.nome
            """)
    List<SaldoEstoque> buscarDoProdutoNasEmpresas(@Param("produtoId") Long produtoId,
                                                  @Param("empresaIds") java.util.Collection<Long> empresaIds);

    Optional<SaldoEstoque> findByProdutoIdAndDepositoId(Long produtoId, Long depositoId);

    /**
     * Mesma busca, mas com {@code SELECT ... FOR UPDATE}: serializa movimentos concorrentes do mesmo
     * produto/depósito. Sem o lock, duas saídas simultâneas liam o mesmo saldo e ambas passavam na
     * checagem de saldo insuficiente (atualização perdida → estoque vendido a mais).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SaldoEstoque s WHERE s.produtoId = :produtoId AND s.deposito.id = :depositoId")
    Optional<SaldoEstoque> buscarParaAtualizar(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId);

    Page<SaldoEstoque> findByProdutoId(Long produtoId, Pageable pageable);

    Page<SaldoEstoque> findByDepositoId(Long depositoId, Pageable pageable);

    /**
     * Variante não paginada, com {@code JOIN FETCH} do depósito — usada pela exportação
     * PDF/Excel (documento inteiro, não uma página de grade). {@code JOIN FETCH}
     * necessário aqui, diferente de {@code EstoqueMovimentoRepository} (que só expõe
     * {@code depositoId}, seguro contra N+1 via o próprio proxy lazy): o mapeamento pra
     * {@code SaldoEstoqueResponse} lê {@code deposito.getNome()}, que de fato inicializa
     * o proxy — sem fetch antecipado, um relatório sem paginação dispararia 1 SELECT por
     * linha. Os 2 parâmetros opcionais cobrem os 3 filtros possíveis numa query só
     * (ambos nulos = todos os saldos).
     */
    @Query("""
            SELECT s FROM SaldoEstoque s JOIN FETCH s.deposito
            WHERE (:produtoId IS NULL OR s.produtoId = :produtoId)
            AND (:depositoId IS NULL OR s.deposito.id = :depositoId)
            AND (:empresaId IS NULL OR s.deposito.empresaId = :empresaId)
            """)
    List<SaldoEstoque> buscarParaRelatorio(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
                                           @Param("empresaId") Long empresaId);

    @Query("""
            SELECT s FROM SaldoEstoque s
            WHERE (:produtoId IS NULL OR s.produtoId = :produtoId)
            AND (:depositoId IS NULL OR s.deposito.id = :depositoId)
            AND (:empresaId IS NULL OR s.deposito.empresaId = :empresaId)
            """)
    Page<SaldoEstoque> filtrar(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
                               @Param("empresaId") Long empresaId, Pageable pageable);

    /** Sem paginação — uso interno pra abrir inventário físico (snapshot de todos os saldos do depósito). */
    List<SaldoEstoque> findAllByDepositoId(Long depositoId);

    List<SaldoEstoque> findAllByDepositoIdAndQuantidadeGreaterThan(Long depositoId, java.math.BigDecimal quantidadeMinima);

    List<SaldoEstoque> findByProdutoIdIn(List<Long> produtoIds);
}
