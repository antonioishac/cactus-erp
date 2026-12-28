package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FichaTecnicaRepository extends JpaRepository<FichaTecnica, Long> {

    @Query("""
            select f from FichaTecnica f where f.empresaId = :empresaId
              and (:produtoId is null or f.produtoId = :produtoId)
              and (:tipo is null or f.tipo = :tipo)
              and (:situacao is null or f.situacao = :situacao)
              and (:descricao is null or f.descricao like concat('%', :descricao, '%'))
            """)
    Page<FichaTecnica> buscar(@Param("empresaId") Long empresaId, @Param("produtoId") Long produtoId,
            @Param("tipo") TipoFicha tipo, @Param("situacao") Situacao situacao, @Param("descricao") String descricao,
            Pageable pageable);

    @Query("select coalesce(max(f.versao), 0) from FichaTecnica f where f.empresaId = :empresaId and f.produtoId = :produtoId")
    int ultimaVersao(@Param("empresaId") Long empresaId, @Param("produtoId") Long produtoId);

    @Query("select distinct f.produtoId from FichaTecnica f where f.empresaId = :empresaId and f.tipo = :tipo")
    List<Long> produtosComFicha(@Param("empresaId") Long empresaId, @Param("tipo") TipoFicha tipo);

    /** Arestas produto → insumo das fichas ativas da empresa, menos a ficha que está sendo salva. */
    @Query("""
            select f.produtoId as produtoId, i.produtoId as insumoId from FichaTecnica f join f.itens i
            where f.empresaId = :empresaId and f.situacao = :situacao and (:ignorar is null or f.id <> :ignorar)
            """)
    List<Aresta> arestas(@Param("empresaId") Long empresaId, @Param("situacao") Situacao situacao, @Param("ignorar") Long ignorar);

    List<FichaTecnica> findByEmpresaIdAndSituacao(Long empresaId, Situacao situacao);

    List<FichaTecnica> findByEmpresaIdAndProdutoIdInAndSituacao(Long empresaId, Collection<Long> produtoIds, Situacao situacao);

    interface Aresta {
        Long getProdutoId();

        Long getInsumoId();
    }
}
