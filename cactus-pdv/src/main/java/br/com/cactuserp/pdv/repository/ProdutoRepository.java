package br.com.cactuserp.pdv.repository;

import br.com.cactuserp.pdv.entity.Produto;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProdutoRepository extends JpaRepository<Produto, Long> {

    /** O que não dá para passar no leitor: sem GTIN ou vendido pela balança (hortifrúti, padaria). */
    @Query("SELECT p FROM Produto p WHERE (p.gtin IS NULL OR p.gtin IN ('', 'SEM GTIN') OR p.codigoBalanca IS NOT NULL) "
            + "AND (p.situacao IS NULL OR p.situacao <> 'I') AND p.valorVenda > 0 ORDER BY p.descricaoPdv")
    List<Produto> listarSemCodigoDeBarras(Pageable pagina);

    /** Pares (id do produto, nome do grupo) para as abas do quiosque. */
    @Query(value = "SELECT p.ID, g.NOME FROM PRODUTO p JOIN PRODUTO_SUBGRUPO s ON s.ID = p.ID_PRODUTO_SUBGRUPO "
            + "JOIN PRODUTO_GRUPO g ON g.ID = s.ID_PRODUTO_GRUPO WHERE p.ID IN (:ids)", nativeQuery = true)
    List<Object[]> categoriasDe(@Param("ids") List<Long> ids);

    Optional<Produto> findByGtin(String codigo);

    boolean existsByGtin(String codigo);

    @Query("SELECT p FROM Produto p WHERE LOWER(p.descricao) LIKE LOWER(CONCAT('%', :descricao, '%'))")
    List<Produto> buscarPorDescricao(@Param("descricao") String descricao);

    Optional<Produto> findByCodigoBalanca(Integer codigo);
}