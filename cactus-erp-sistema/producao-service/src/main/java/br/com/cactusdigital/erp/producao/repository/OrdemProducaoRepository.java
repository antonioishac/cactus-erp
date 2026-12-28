package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface OrdemProducaoRepository extends JpaRepository<OrdemProducao, Long> {

    @Query("""
            select o from OrdemProducao o where o.empresaId = :empresaId
              and (:situacao is null or o.situacao = :situacao)
              and (:produtoId is null or o.produtoId = :produtoId)
            """)
    Page<OrdemProducao> buscar(Long empresaId, SituacaoOrdem situacao, Long produtoId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrdemProducao o where o.id = :id")
    Optional<OrdemProducao> travar(Long id);

    /** Insumos previstos nas ordens liberadas ou em produção. */
    @Query("""
            select m from OrdemProducaoMaterial m join fetch m.ordem o
            where o.empresaId = :empresaId and m.produtoId in :produtoIds
              and o.situacao in (br.com.cactusdigital.erp.producao.entity.SituacaoOrdem.LIBERADA,
                                 br.com.cactusdigital.erp.producao.entity.SituacaoOrdem.EM_PRODUCAO)
            """)
    List<br.com.cactusdigital.erp.producao.entity.OrdemProducaoMaterial> materiaisEmAberto(Long empresaId,
            Collection<Long> produtoIds);

    /** [centroId, minutos previstos, quantidade planejada, quantidade produzida] das operações das ordens abertas. */
    @Query("""
            select op.centro.id, op.minutosPrevistos, o.quantidadePlanejada, o.quantidadeProduzida
            from OrdemProducao o join o.operacoes op
            where o.empresaId = :empresaId and o.situacao in (
                br.com.cactusdigital.erp.producao.entity.SituacaoOrdem.PLANEJADA,
                br.com.cactusdigital.erp.producao.entity.SituacaoOrdem.LIBERADA,
                br.com.cactusdigital.erp.producao.entity.SituacaoOrdem.EM_PRODUCAO)
            """)
    List<Object[]> operacoesEmAberto(Long empresaId);
}
