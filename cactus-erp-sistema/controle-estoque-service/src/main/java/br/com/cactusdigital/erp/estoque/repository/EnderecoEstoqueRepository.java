package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.EnderecoEstoque;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EnderecoEstoqueRepository extends JpaRepository<EnderecoEstoque, Long> {

    List<EnderecoEstoque> findByDepositoIdOrderByRuaAscPredioAscNivelAscPosicaoAsc(Long depositoId);

    boolean existsByDepositoIdAndRuaAndPredioAndNivelAndPosicao(Long depositoId, String rua, String predio,
            String nivel, String posicao);

    /** Só o depósito, sem carregar a entidade: o saldo precisa ser travado antes do endereço. */
    @Query("SELECT e.depositoId FROM EnderecoEstoque e WHERE e.id = :id")
    Optional<Long> depositoDe(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EnderecoEstoque e WHERE e.id = :id")
    Optional<EnderecoEstoque> travar(@Param("id") Long id);
}
