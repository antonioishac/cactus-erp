package br.com.cactusdigital.erp.compras.repository;

import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoCompraRepository extends JpaRepository<PedidoCompra, Long> {

    /**
     * {@code SELECT ... FOR UPDATE} do pedido: serializa recebimentos simultâneos do mesmo pedido. Sem ele, a
     * checagem "quantidade ≤ pendente" lia o mesmo valor nas duas chamadas e só o deadlock do InnoDB impedia
     * receber a mais (com erro 500 para a perdedora).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PedidoCompra p WHERE p.id = :id")
    Optional<PedidoCompra> buscarParaAtualizar(@Param("id") Long id);

    Page<PedidoCompra> findByFornecedorId(Long fornecedorId, Pageable pageable);

    /** Aguardando o fornecedor com a previsão de entrega vencida. */
    @Query("SELECT p FROM PedidoCompra p WHERE p.dataPrevistaEntrega < :hoje AND p.situacao IN :situacoes "
            + "AND (:fornecedorId IS NULL OR p.fornecedorId = :fornecedorId)")
    Page<PedidoCompra> atrasados(@Param("fornecedorId") Long fornecedorId, @Param("hoje") LocalDate hoje,
            @Param("situacoes") List<br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra> situacoes, Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 ao montar a página com os itens já
     * carregados — ver {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT p FROM PedidoCompra p LEFT JOIN FETCH p.itens WHERE p.id IN :ids")
    List<PedidoCompra> buscarComItens(@Param("ids") List<Long> ids);

    /** Mesma técnica acima, aplicada a uma lista não paginada (relatório por período) —
     * evita N+1 ao contar {@code itens.size()} de cada pedido na agregação em memória. */
    @Query("SELECT DISTINCT p FROM PedidoCompra p LEFT JOIN FETCH p.itens WHERE p.dataPedido BETWEEN :inicio AND :fim")
    List<PedidoCompra> buscarComItensPorPeriodo(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);
}
