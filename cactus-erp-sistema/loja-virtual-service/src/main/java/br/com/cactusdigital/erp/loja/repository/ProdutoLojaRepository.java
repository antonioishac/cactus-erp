package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import br.com.cactusdigital.erp.common.domain.Situacao;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProdutoLojaRepository extends JpaRepository<ProdutoLoja, Long> {

    Page<ProdutoLoja> findByLojaId(Long lojaId, Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code variantes} — ver {@code PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT p FROM ProdutoLoja p LEFT JOIN FETCH p.variantes WHERE p.id IN :ids")
    List<ProdutoLoja> buscarComVariantes(@Param("ids") List<Long> ids);

    /** Vitrine pública: só produtos ativos da loja, com filtro opcional de categoria e de nome ({@code nomeLike} já em minúsculas com %). */
    @Query("""
            SELECT p FROM ProdutoLoja p
            WHERE p.lojaId = :lojaId AND p.situacao = :situacao
              AND (:categoriaId IS NULL OR p.categoriaLoja.id = :categoriaId)
              AND (:nomeLike IS NULL OR LOWER(p.nome) LIKE :nomeLike)
            """)
    Page<ProdutoLoja> buscarParaVitrine(@Param("lojaId") Long lojaId, @Param("situacao") Situacao situacao,
            @Param("categoriaId") Long categoriaId, @Param("nomeLike") String nomeLike, Pageable pageable);

    Optional<ProdutoLoja> findByIdAndLojaIdAndSituacao(Long id, Long lojaId, Situacao situacao);
}
