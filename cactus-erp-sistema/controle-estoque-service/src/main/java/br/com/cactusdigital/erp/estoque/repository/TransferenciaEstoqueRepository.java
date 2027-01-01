package br.com.cactusdigital.erp.estoque.repository;

import java.util.Optional;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.estoque.entity.TransferenciaEstoque;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferenciaEstoqueRepository extends JpaRepository<TransferenciaEstoque, Long> {

    java.util.List<TransferenciaEstoque> findByDocumentoIdOrderById(Long documentoId);

    /**
     * {@code FOR UPDATE}: serializa enviar/receber/cancelar da mesma transferência. Sem ele, chamadas simultâneas
     * liam a mesma situação e cada uma movimentava o estoque (envio e recebimento em dobro).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TransferenciaEstoque t WHERE t.id = :id")
    Optional<TransferenciaEstoque> buscarParaAtualizar(@Param("id") Long id);


    Page<TransferenciaEstoque> findByDepositoOrigemEmpresaIdOrDepositoDestinoEmpresaId(Long origemEmpresaId,
            Long destinoEmpresaId, Pageable pageable);

    Page<TransferenciaEstoque> findByDepositoOrigemIdOrDepositoDestinoId(Long depositoOrigemId, Long depositoDestinoId, Pageable pageable);
}
