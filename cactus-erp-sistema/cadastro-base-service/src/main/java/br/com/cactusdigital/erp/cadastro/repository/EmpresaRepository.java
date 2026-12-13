package br.com.cactusdigital.erp.cadastro.repository;

import br.com.cactusdigital.erp.cadastro.entity.Empresa;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {

    Page<Empresa> findByRazaoSocialContainingIgnoreCaseOrNomeFantasiaContainingIgnoreCase(
            String razaoSocial, String nomeFantasia, Pageable pageable);

    /** Lookup em lote id -> nome (nome fantasia, ou razão social se vazio) pros relatórios exportados dos outros serviços. */
    @Query("SELECT new br.com.cactusdigital.erp.cadastro.dto.NomeItem(e.id, COALESCE(NULLIF(e.nomeFantasia, ''), e.razaoSocial)) FROM Empresa e WHERE e.id IN :ids")
    List<br.com.cactusdigital.erp.cadastro.dto.NomeItem> buscarNomes(@Param("ids") Collection<Long> ids);
}
