package br.com.cactusdigital.erp.financeiro.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RecebivelCartaoRepository extends JpaRepository<RecebivelCartao, Long>, JpaSpecificationExecutor<RecebivelCartao> {

    boolean existsByPdvDispositivoIdAndTefTransacaoIdAndParcela(String pdvDispositivoId, String tefTransacaoId, int parcela);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RecebivelCartao> findByEmpresaIdAndVendaRegistroIdAndSituacaoNot(Long empresaId, Long vendaRegistroId, SituacaoRecebivel situacao);

    /** Trava o registro: a situação conferida é a mesma que será gravada. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM RecebivelCartao e WHERE e.id = :id")
    Optional<RecebivelCartao> buscarParaAtualizar(@Param("id") Long id);
}
