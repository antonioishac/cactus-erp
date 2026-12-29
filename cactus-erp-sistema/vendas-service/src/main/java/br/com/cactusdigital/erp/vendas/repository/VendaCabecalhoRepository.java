package br.com.cactusdigital.erp.vendas.repository;

import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VendaCabecalhoRepository extends JpaRepository<VendaCabecalho, Long> {

    /**
     * {@code SELECT ... FOR UPDATE}: serializa operações que mudam a situação da venda. Sem ele, duas confirmações
     * simultâneas liam RASCUNHO e ambas executavam a saga (estoque baixado e contas a receber geradas em dobro).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VendaCabecalho v WHERE v.id = :id")
    Optional<VendaCabecalho> buscarParaAtualizar(@Param("id") Long id);

    Page<VendaCabecalho> findBySituacaoAndSeparacaoConcluidaEmIsNull(SituacaoVenda situacao, Pageable pageable);

    Page<VendaCabecalho> findByClienteId(Long clienteId, Pageable pageable);

    /** Usado pelos relatórios de vendas (Fase 17) — só vendas efetivamente concluídas. */
    List<VendaCabecalho> findBySituacaoAndDataVendaBetween(SituacaoVenda situacao, LocalDate dataInicio, LocalDate dataFim);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code itens} — ver
     * {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT v FROM VendaCabecalho v LEFT JOIN FETCH v.itens WHERE v.id IN :ids")
    List<VendaCabecalho> buscarComItens(@Param("ids") List<Long> ids);

    java.util.Optional<br.com.cactusdigital.erp.vendas.entity.VendaCabecalho> findByPedidoLojaId(Long pedidoLojaId);
}
