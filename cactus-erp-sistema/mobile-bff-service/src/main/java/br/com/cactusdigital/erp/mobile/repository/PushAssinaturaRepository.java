package br.com.cactusdigital.erp.mobile.repository;

import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushAssinaturaRepository extends JpaRepository<PushAssinatura, Long> {

    @org.springframework.data.jpa.repository.Query("select distinct a.empresaId from PushAssinatura a")
    java.util.List<Long> empresas();

    Optional<PushAssinatura> findByEndpointHash(String endpointHash);

    List<PushAssinatura> findByEmpresaId(Long empresaId);

    long deleteByEndpointHashAndUsuarioId(String endpointHash, Long usuarioId);
}
