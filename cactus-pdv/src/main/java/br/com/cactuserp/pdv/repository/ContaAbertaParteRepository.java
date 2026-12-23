package br.com.cactuserp.pdv.repository;

import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.StatusParteConta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ContaAbertaParteRepository extends JpaRepository<ContaAbertaParte, Long> {

    @Query("SELECT p FROM ContaAbertaParte p WHERE p.contaAberta.id = :conta "
            + "AND p.status <> br.com.cactuserp.pdv.entity.StatusParteConta.X ORDER BY p.numero")
    List<ContaAbertaParte> listarAtivas(@Param("conta") Long idConta);

    Optional<ContaAbertaParte> findFirstByIdPdvVendaCabecalhoAndStatus(Long idVenda, StatusParteConta status);

    @Query("SELECT COALESCE(MAX(p.numero), 0) FROM ContaAbertaParte p WHERE p.contaAberta.id = :conta")
    int maiorNumero(@Param("conta") Long idConta);
}
