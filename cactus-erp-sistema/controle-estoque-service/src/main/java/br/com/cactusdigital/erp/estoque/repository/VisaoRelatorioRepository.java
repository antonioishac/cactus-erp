package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.VisaoRelatorio;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VisaoRelatorioRepository extends JpaRepository<VisaoRelatorio, Long> {

    @Query("""
            SELECT v FROM VisaoRelatorio v
            WHERE v.empresaId = :empresaId AND (v.usuarioId = :usuarioId OR v.compartilhada = true)
            ORDER BY v.favorita DESC, v.nome
            """)
    List<VisaoRelatorio> visiveis(@Param("empresaId") Long empresaId, @Param("usuarioId") Long usuarioId);

    Optional<VisaoRelatorio> findByIdAndEmpresaIdAndUsuarioId(Long id, Long empresaId, Long usuarioId);
}
