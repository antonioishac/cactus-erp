package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushLimite;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushLimiteRepository extends JpaRepository<PushLimite, Long> {

    Optional<PushLimite> findByLojaId(Long lojaId);
}
