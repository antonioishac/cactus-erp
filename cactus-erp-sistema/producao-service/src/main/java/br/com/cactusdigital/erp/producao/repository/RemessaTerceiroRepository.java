package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.RemessaTerceiro;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RemessaTerceiroRepository extends JpaRepository<RemessaTerceiro, Long> {

    Page<RemessaTerceiro> findByEmpresaId(Long empresaId, Pageable pageable);

    Page<RemessaTerceiro> findByEmpresaIdAndPendente(Long empresaId, boolean pendente, Pageable pageable);
}
