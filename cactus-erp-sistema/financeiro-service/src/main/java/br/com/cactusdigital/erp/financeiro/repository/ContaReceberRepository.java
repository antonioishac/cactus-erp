package br.com.cactusdigital.erp.financeiro.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.financeiro.entity.ContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContaReceberRepository extends JpaRepository<ContaReceber, Long> {

    /** {@code FOR UPDATE}: serializa baixa/estorno/cancelamento/renegociação do mesmo título (chamadas simultâneas duplicavam o efeito financeiro). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ContaReceber c WHERE c.id = :id")
    Optional<ContaReceber> buscarParaAtualizar(@Param("id") Long id);


    Page<ContaReceber> findByEmpresaId(Long empresaId, Pageable pageable);

    Page<ContaReceber> findByClienteId(Long clienteId, Pageable pageable);

    boolean existsByOrigemTipoAndOrigemId(br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber origemTipo, Long origemId);

    /** Usado por {@code ContaReceberService#estornarPorVenda} — compensação de saga chamada pelo {@code vendas-service} (ver {@code common.saga.SagaOrchestrator}). */
    @org.springframework.data.jpa.repository.Query("select c.id from ContaReceber c where c.origemTipo = :tipo and c.origemId = :origemId")
    List<Long> idsPorOrigem(@org.springframework.data.repository.query.Param("tipo") OrigemContaReceber tipo,
            @org.springframework.data.repository.query.Param("origemId") Long origemId);

    List<ContaReceber> findByOrigemTipoAndOrigemId(br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber origemTipo, Long origemId);

    /** Usado por {@code FluxoCaixaService} — só títulos ainda em aberto (ABERTA/PARCIAL), é fluxo de caixa PROJETADO, não realizado. */
    List<ContaReceber> findByEmpresaIdAndDataVencimentoBetweenAndSituacaoIn(
            Long empresaId, LocalDate dataInicio, LocalDate dataFim, List<SituacaoTitulo> situacoes);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code baixas} — ver {@code PaginatedFetchSupport}. */
    /** Títulos de fiado ainda em aberto de um cliente, do mais antigo pro mais novo — ordem em que um
     * pagamento de fiado do PDV é abatido (ver {@code FinanceiroPdvService}). */
    @Query("""
            SELECT c FROM ContaReceber c
            WHERE c.empresaId = :empresaId AND c.clienteId = :clienteId
              AND c.origemTipo = br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber.FIADO_PDV
              AND c.situacao IN (br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo.ABERTA,
                                 br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo.PARCIAL)
            ORDER BY c.dataVencimento ASC, c.id ASC
            """)
    List<ContaReceber> buscarFiadoEmAberto(@Param("empresaId") Long empresaId, @Param("clienteId") Long clienteId);

    @Query("SELECT DISTINCT c FROM ContaReceber c LEFT JOIN FETCH c.baixas WHERE c.id IN :ids")
    List<ContaReceber> buscarComBaixas(@Param("ids") List<Long> ids);
}
