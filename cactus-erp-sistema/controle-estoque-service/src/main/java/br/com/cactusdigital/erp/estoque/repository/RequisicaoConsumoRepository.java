package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse;
import br.com.cactusdigital.erp.estoque.entity.RequisicaoConsumo;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface RequisicaoConsumoRepository extends JpaRepository<RequisicaoConsumo, Long> {

    @Query("select r from RequisicaoConsumo r where r.depositoId in (select d.id from Deposito d where d.empresaId = :empresaId) order by r.id desc")
    Page<RequisicaoConsumo> buscar(Long empresaId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RequisicaoConsumo r where r.id = :id")
    Optional<RequisicaoConsumo> travar(Long id);

    @Query("""
            select new br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse(
                r.centroCustoId, max(r.centroCustoNome), count(r), sum(r.custoTotal))
            from RequisicaoConsumo r
            where r.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoRequisicaoConsumo.ATENDIDA
              and r.dataAtendimento >= :de and r.dataAtendimento < :ate
              and r.depositoId in (select d.id from Deposito d where d.empresaId = :empresaId)
            group by r.centroCustoId
            order by sum(r.custoTotal) desc""")
    List<ConsumoCentroCustoResponse> resumo(Long empresaId, Instant de, Instant ate);
}
