package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.DevolucaoCompra;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DevolucaoCompraRepository extends JpaRepository<DevolucaoCompra, Long> {

    Optional<DevolucaoCompra> findByPedidoIdAndChave(Long pedidoId, String chave);

    List<DevolucaoCompra> findByPedidoIdAndConcluidaTrueOrderById(Long pedidoId);

    List<DevolucaoCompra> findByPedidoIdAndConcluidaFalse(Long pedidoId);

    @Query("SELECT COALESCE(SUM(i.quantidade), 0) FROM DevolucaoCompraItem i WHERE i.pedidoCompraItem.id = :itemId "
            + "AND i.devolucao.estornadaEm IS NULL")
    BigDecimal quantidadeDevolvida(@Param("itemId") Long itemId);
}
