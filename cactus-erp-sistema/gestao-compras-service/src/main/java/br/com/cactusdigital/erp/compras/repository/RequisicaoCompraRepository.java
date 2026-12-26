package br.com.cactusdigital.erp.compras.repository;

import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.compras.entity.RequisicaoCompra;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RequisicaoCompraRepository extends JpaRepository<RequisicaoCompra, Long> {

    /** Filtro por empresa inclui as sem empresa (antigas), para não sumirem da tela. */
    @Query("""
            SELECT r FROM RequisicaoCompra r
            WHERE (:empresaId IS NULL OR r.empresaId = :empresaId OR r.empresaId IS NULL)
              AND (:colaboradorId IS NULL OR r.colaboradorId = :colaboradorId)""")
    Page<RequisicaoCompra> filtrar(@Param("empresaId") Long empresaId, @Param("colaboradorId") Long colaboradorId,
            Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 ao montar a página com os itens já
     * carregados — ver {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT r FROM RequisicaoCompra r LEFT JOIN FETCH r.itens WHERE r.id IN :ids")
    List<RequisicaoCompra> buscarComItens(@Param("ids") List<Long> ids);

    /** Trava o registro: a situação conferida é a mesma que será gravada. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM RequisicaoCompra e WHERE e.id = :id")
    Optional<RequisicaoCompra> buscarParaAtualizar(@Param("id") Long id);
}
