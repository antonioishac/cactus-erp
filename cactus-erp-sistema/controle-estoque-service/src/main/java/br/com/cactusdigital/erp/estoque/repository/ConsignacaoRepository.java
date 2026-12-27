package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.Consignacao;
import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface ConsignacaoRepository extends JpaRepository<Consignacao, Long> {

    @Query("""
            SELECT c FROM Consignacao c
            WHERE (:tipo IS NULL OR c.tipo = :tipo)
            AND (:empresaId IS NULL OR c.depositoId IN (SELECT d.id FROM Deposito d WHERE d.empresaId = :empresaId))
            """)
    Page<Consignacao> buscar(@Param("tipo") TipoConsignacao tipo, @Param("empresaId") Long empresaId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Consignacao c WHERE c.id = :id")
    Optional<Consignacao> travar(@Param("id") Long id);
}
