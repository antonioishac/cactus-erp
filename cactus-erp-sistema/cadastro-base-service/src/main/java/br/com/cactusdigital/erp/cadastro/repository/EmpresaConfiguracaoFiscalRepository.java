package br.com.cactusdigital.erp.cadastro.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.cadastro.entity.EmpresaConfiguracaoFiscal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmpresaConfiguracaoFiscalRepository extends JpaRepository<EmpresaConfiguracaoFiscal, Long> {

    Optional<EmpresaConfiguracaoFiscal> findByEmpresaId(Long empresaId);

    /** Trava a linha até o fim da transação: duas emissões nunca reservam o mesmo número. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EmpresaConfiguracaoFiscal e WHERE e.empresa.id = :empresaId")
    Optional<EmpresaConfiguracaoFiscal> buscarParaReservarNumero(@Param("empresaId") Long empresaId);
}
