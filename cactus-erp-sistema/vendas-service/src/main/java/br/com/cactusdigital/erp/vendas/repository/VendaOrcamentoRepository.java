package br.com.cactusdigital.erp.vendas.repository;

import br.com.cactusdigital.erp.vendas.entity.VendaOrcamento;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VendaOrcamentoRepository extends JpaRepository<VendaOrcamento, Long> {

    /** {@code FOR UPDATE}: serializa a conversão do orçamento em venda (duas chamadas simultâneas geravam duas vendas). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM VendaOrcamento o WHERE o.id = :id")
    Optional<VendaOrcamento> buscarParaAtualizar(@Param("id") Long id);

    /** Sem escopo de empresa: roda pelo agendamento, para todas as filiais. */
    @Modifying
    @Query("UPDATE VendaOrcamento o SET o.situacao = br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento.EXPIRADO, "
            + "o.dataAtualizacao = :agora, o.atualizadoPor = 'agendamento' "
            + "WHERE o.validade < :hoje AND o.situacao IN ("
            + "br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento.ENVIADO, "
            + "br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento.APROVADO)")
    int expirarVencidos(@Param("hoje") LocalDate hoje, @Param("agora") Instant agora);

    List<VendaOrcamento> findTop100ByEmpresaIdAndSituacaoOrderByIdDesc(Long empresaId, SituacaoOrcamento situacao);

    Page<VendaOrcamento> findByClienteId(Long clienteId, Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code itens} — ver
     * {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT o FROM VendaOrcamento o LEFT JOIN FETCH o.itens WHERE o.id IN :ids")
    List<VendaOrcamento> buscarComItens(@Param("ids") List<Long> ids);
}
