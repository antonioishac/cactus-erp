package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LojaRepository extends JpaRepository<Loja, Long> {

    java.util.List<br.com.cactusdigital.erp.loja.entity.Loja> findByDepositoErpIdNotNull();


    Optional<Loja> findBySubdominioAndSituacaoAndSituacaoAssinatura(
            String subdominio, Situacao situacao, SituacaoAssinatura situacaoAssinatura);

    boolean existsByEmpresaIdNot(Long empresaId);

    java.util.List<br.com.cactusdigital.erp.loja.entity.Loja> findByEmpresaId(Long empresaId);

    org.springframework.data.domain.Page<br.com.cactusdigital.erp.loja.entity.Loja> findByEmpresaIdIsNullOrEmpresaId(
            Long empresaId, org.springframework.data.domain.Pageable pageable);

    boolean existsBySubdominio(String subdominio);

    boolean existsBySubdominioAndIdNot(String subdominio, Long id);
}
