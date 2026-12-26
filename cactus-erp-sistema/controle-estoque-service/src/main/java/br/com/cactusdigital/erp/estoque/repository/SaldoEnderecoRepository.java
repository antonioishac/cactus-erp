package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.SaldoEndereco;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SaldoEnderecoRepository extends JpaRepository<SaldoEndereco, Long> {

    /** Leitura com trava: enxerga o que outras transações já gravaram. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM SaldoEndereco s
            WHERE s.produtoId = :produtoId AND s.endereco.depositoId = :depositoId
            ORDER BY s.id
            """)
    List<SaldoEndereco> travarDoProduto(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SaldoEndereco s WHERE s.endereco.id = :enderecoId")
    List<SaldoEndereco> travarDoEndereco(@Param("enderecoId") Long enderecoId);

    boolean existsByEnderecoId(Long enderecoId);

    List<SaldoEndereco> findByEnderecoDepositoId(Long depositoId);

    @Query("""
            SELECT new br.com.cactusdigital.erp.estoque.dto.LocalizacaoResponse(s.produtoId, d.nome,
                concat(e.rua, '-', e.predio, '-', e.nivel, '-', e.posicao), s.quantidade)
            FROM SaldoEndereco s JOIN s.endereco e JOIN Deposito d ON d.id = e.depositoId
            WHERE d.empresaId = :empresaId AND s.produtoId IN :produtoIds
            ORDER BY d.nome, e.rua, e.predio, e.nivel, e.posicao
            """)
    List<br.com.cactusdigital.erp.estoque.dto.LocalizacaoResponse> localizar(@Param("empresaId") Long empresaId,
            @Param("produtoIds") List<Long> produtoIds);
}
