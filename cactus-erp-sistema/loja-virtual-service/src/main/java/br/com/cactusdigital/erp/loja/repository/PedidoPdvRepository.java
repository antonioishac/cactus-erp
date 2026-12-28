package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PedidoPdvRepository extends Repository<Pedido, Long> {

    @Query("""
            SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.clienteLoja LEFT JOIN FETCH p.itens
            WHERE p.lojaId IN :lojaIds AND p.situacao IN :situacoes ORDER BY p.id
            """)
    List<Pedido> abertos(@Param("lojaIds") Collection<Long> lojaIds,
            @Param("situacoes") Collection<SituacaoPedido> situacoes);
}
