package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.AvaliacaoProduto;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AvaliacaoProdutoRepository extends JpaRepository<AvaliacaoProduto, Long> {

    record Resumo(Long produtoId, Double media, Long total) {
    }

    boolean existsByClienteLojaIdAndProdutoLojaId(Long clienteLojaId, Long produtoLojaId);

    @Query("SELECT a.produtoLojaId FROM AvaliacaoProduto a WHERE a.clienteLojaId = :clienteId")
    List<Long> produtosAvaliadosPor(@Param("clienteId") Long clienteId);

    Page<AvaliacaoProduto> findByProdutoLojaIdAndOcultaFalse(Long produtoLojaId, Pageable pageable);

    Page<AvaliacaoProduto> findByProdutoLojaIdAndOcultaFalseAndNota(Long produtoLojaId, int nota, Pageable pageable);

    /** Pares (nota, quantidade) das avaliações publicadas do produto. */
    @Query("SELECT a.nota, COUNT(a) FROM AvaliacaoProduto a WHERE a.produtoLojaId = :id AND a.oculta = false GROUP BY a.nota")
    List<Object[]> distribuicao(@Param("id") Long produtoId);

    List<AvaliacaoProduto> findByClienteLojaId(Long clienteLojaId);

    @org.springframework.data.jpa.repository.Modifying
    long deleteByClienteLojaId(Long clienteLojaId);

    Page<AvaliacaoProduto> findByLojaId(Long lojaId, Pageable pageable);

    @Query("""
            SELECT new br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository$Resumo(a.produtoLojaId, AVG(a.nota), COUNT(a))
            FROM AvaliacaoProduto a
            WHERE a.produtoLojaId IN :ids AND a.oculta = false
            GROUP BY a.produtoLojaId
            """)
    List<Resumo> resumir(@Param("ids") Collection<Long> ids);
}
