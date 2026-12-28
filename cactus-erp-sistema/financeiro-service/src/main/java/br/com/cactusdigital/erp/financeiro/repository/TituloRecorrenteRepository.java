package br.com.cactusdigital.erp.financeiro.repository;

import br.com.cactusdigital.erp.financeiro.entity.TituloRecorrente;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface TituloRecorrenteRepository extends JpaRepository<TituloRecorrente, Long> {

    List<TituloRecorrente> findByEmpresaIdOrderByDescricaoAsc(Long empresaId);

    /** {@code FOR UPDATE}: duas gerações simultâneas da mesma empresa esperam uma à outra. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<TituloRecorrente> findByEmpresaIdAndAtivoTrueOrderById(Long empresaId);
}
