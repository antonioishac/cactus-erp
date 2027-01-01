package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    Page<Pedido> findByLojaId(Long lojaId, Pageable pageable);

    Page<Pedido> findByClienteLojaId(Long clienteLojaId, Pageable pageable);

    java.util.List<Pedido> findByClienteLojaId(Long clienteLojaId);

    boolean existsByClienteLojaIdAndSituacaoIn(Long clienteLojaId, java.util.Collection<SituacaoPedido> situacoes);

    /** Só existência/posse: não carregar o pedido antes do {@code FOR UPDATE} da devolução. */
    @Query("SELECT p.id FROM Pedido p WHERE p.id = :id AND p.clienteLoja.id = :clienteId")
    java.util.Optional<Long> findByIdAndClienteLojaId(@Param("id") Long id, @Param("clienteId") Long clienteId);

    java.util.Optional<Pedido> findByCarrinhoId(Long carrinhoId);

    /** Só o id: não carregar o pedido antes do {@code FOR UPDATE}. */
    @Query("SELECT p.id FROM Pedido p WHERE p.carrinhoId = :carrinhoId")
    java.util.Optional<Long> idDoCarrinho(@Param("carrinhoId") Long carrinhoId);

    List<Pedido> findByEntregadorIdAndSituacaoInOrderById(Long entregadorId, java.util.Collection<SituacaoPedido> situacoes);

    List<Pedido> findByEntregadorIdAndSituacaoAndAcertoEmIsNullOrderById(Long entregadorId, SituacaoPedido situacao);

    /**
     * Ids de pedidos ainda sem pagamento criados antes do limite — candidatos a expirar. Ficam de fora os que têm PIX ou
     * boleto ainda dentro da validade (o boleto vence em dias; cancelar antes faria o pagamento ser reembolsado).
     */
    @Query("SELECT p.id FROM Pedido p WHERE p.situacao = :situacao AND p.dataCriacao < :limite AND NOT EXISTS "
            + "(SELECT g.id FROM PagamentoPedido g WHERE g.pedidoId = p.id AND g.expiraEm > :agora "
            + "AND g.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoPagamento.PENDENTE) ORDER BY p.id")
    List<Long> buscarIdsPorSituacaoCriadosAntes(@Param("situacao") SituacaoPedido situacao, @Param("limite") Instant limite,
            @Param("agora") Instant agora);

    /** {@code FOR UPDATE}: transições de situação (pagar/cancelar/enviar) do mesmo pedido são serializadas. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.id = :id")
    java.util.Optional<Pedido> buscarParaAtualizar(@Param("id") Long id);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code itens} — ver {@code PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.itens WHERE p.id IN :ids")
    List<Pedido> buscarComItens(@Param("ids") List<Long> ids);

    /**
     * Variante pro relatório de pedidos por período — filtro por {@code dataCriacao}
     * ({@code BaseEntity}, data do checkout), opcionalmente por loja/situação.
     * {@code JOIN FETCH} de {@code clienteLoja} (singular, resolve {@code clienteNome}/
     * {@code clienteEmail}/{@code clienteCpf}) combinado com a coleção {@code itens} (só
     * 1 bag, sem risco de {@code MultipleBagFetchException}) na mesma query.
     */
    @Query("""
            SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.clienteLoja LEFT JOIN FETCH p.itens
            WHERE p.dataCriacao >= :inicio AND p.dataCriacao < :fim
            AND (:lojaId IS NULL OR p.lojaId = :lojaId)
            AND (:situacao IS NULL OR p.situacao = :situacao)
            """)
    List<Pedido> buscarParaRelatorio(
            @Param("inicio") Instant inicio, @Param("fim") Instant fim,
            @Param("lojaId") Long lojaId, @Param("situacao") SituacaoPedido situacao);
}
