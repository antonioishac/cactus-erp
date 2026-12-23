package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.CupomLoja;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CupomLojaRepository extends JpaRepository<CupomLoja, Long> {

    Page<CupomLoja> findByLojaId(Long lojaId, Pageable pageable);

    Optional<CupomLoja> findByLojaIdAndCodigo(Long lojaId, String codigo);

    boolean existsByLojaIdAndCodigo(Long lojaId, String codigo);

    /** Promoções automáticas da loja, travadas em ordem fixa para o checkout escolher a melhor. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CupomLoja c WHERE c.lojaId = :lojaId AND c.automatico = true ORDER BY c.id")
    List<CupomLoja> promocoesParaAtualizar(@Param("lojaId") Long lojaId);

    List<CupomLoja> findByLojaIdAndAutomaticoTrueOrderById(Long lojaId);

    /** {@code FOR UPDATE}: dois checkouts simultâneos não passam do limite de usos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CupomLoja c WHERE c.lojaId = :lojaId AND c.codigo = :codigo")
    Optional<CupomLoja> buscarParaAtualizar(@Param("lojaId") Long lojaId, @Param("codigo") String codigo);
}
