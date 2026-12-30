package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.RecebimentoCompra;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecebimentoCompraRepository extends JpaRepository<RecebimentoCompra, Long> {

    Page<RecebimentoCompra> findByPedidoId(Long pedidoId, Pageable pageable);

    Page<RecebimentoCompra> findByPedidoIdAndIdNot(Long pedidoId, Long id, Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 ao montar a página com os itens já
     * carregados — ver {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT r FROM RecebimentoCompra r LEFT JOIN FETCH r.itens WHERE r.id IN :ids")
    List<RecebimentoCompra> buscarComItens(@Param("ids") List<Long> ids);

    boolean existsByChaveAcessoNfe(String chaveAcessoNfe);

    /** Recebimentos digitados à mão (sem importação de XML) de um pedido. */
    @Query("SELECT COUNT(r) FROM RecebimentoCompra r WHERE r.pedido.id = :pedidoId AND r.id NOT IN "
            + "(SELECT i.recebimentoId FROM ImportacaoNfe i WHERE i.pedidoId = :pedidoId AND i.recebimentoId IS NOT NULL)")
    long contarManuais(@org.springframework.data.repository.query.Param("pedidoId") Long pedidoId);
}
