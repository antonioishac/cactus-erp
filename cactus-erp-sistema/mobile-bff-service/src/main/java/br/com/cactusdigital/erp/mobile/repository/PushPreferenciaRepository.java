package br.com.cactusdigital.erp.mobile.repository;

import br.com.cactusdigital.erp.mobile.entity.PushPreferencia;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PushPreferenciaRepository extends JpaRepository<PushPreferencia, Long> {

    Optional<PushPreferencia> findByEmpresaIdAndUsuarioId(Long empresaId, Long usuarioId);

    List<PushPreferencia> findByEmpresaId(Long empresaId);

    @Query("select p from PushPreferencia p where p.pendenteDesde is not null or p.resumoPendente is not null")
    List<PushPreferencia> comPendencia();
}
