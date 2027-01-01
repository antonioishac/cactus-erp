package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaldoEstoqueLoteRepository extends JpaRepository<SaldoEstoqueLote, Long> {

    /** Lotes com saldo, o que vence primeiro na frente (sem validade por último); travados até o fim da baixa. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("""
            select s from SaldoEstoqueLote s join fetch s.lote l
            where s.produtoId = :produtoId and s.deposito.id = :depositoId and s.quantidade > 0
            order by case when l.dataValidade is null then 1 else 0 end, l.dataValidade, l.id
            """)
    java.util.List<SaldoEstoqueLote> buscarFefoParaBaixa(Long produtoId, Long depositoId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "deposito")
    List<SaldoEstoqueLote> findByLoteId(Long loteId);

    Optional<SaldoEstoqueLote> findByProdutoIdAndDepositoIdAndLoteId(Long produtoId, Long depositoId, Long loteId);

    List<SaldoEstoqueLote> findByProdutoIdAndDepositoId(Long produtoId, Long depositoId);

    @org.springframework.data.jpa.repository.Query("""
            select s from SaldoEstoqueLote s join fetch s.lote l
            where s.deposito.id = :depositoId and s.quantidade <> 0
              and (:produtoId is null or s.produtoId = :produtoId)
            order by s.produtoId, case when l.dataValidade is null then 1 else 0 end, l.dataValidade, l.id
            """)
    List<SaldoEstoqueLote> comSaldo(@org.springframework.data.repository.query.Param("depositoId") Long depositoId,
            @org.springframework.data.repository.query.Param("produtoId") Long produtoId);
}
