package br.com.cactusdigital.erp.mobile.repository;

import br.com.cactusdigital.erp.mobile.entity.Tarefa;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TarefaRepository extends JpaRepository<Tarefa, Long> {

    Optional<Tarefa> findByIdAndEmpresaId(Long id, Long empresaId);

    /** usuarioId nulo = vê todas; senão só as suas e as sem responsável. */
    @Query("""
            select t from Tarefa t where t.empresaId = :empresaId and t.status = :status
            and (:usuarioId is null or t.responsavelId is null or t.responsavelId = :usuarioId)
            order by case when t.prazo is null then 1 else 0 end, t.prazo, t.id desc""")
    Page<Tarefa> buscar(@Param("empresaId") Long empresaId, @Param("status") Tarefa.Status status,
            @Param("usuarioId") Long usuarioId, Pageable pageable);
}
