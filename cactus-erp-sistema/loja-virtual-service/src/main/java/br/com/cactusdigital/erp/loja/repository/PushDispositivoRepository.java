package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushDispositivo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushDispositivoRepository extends JpaRepository<PushDispositivo, Long> {

    Optional<PushDispositivo> findByLojaIdAndTokenHash(Long lojaId, String tokenHash);

    List<PushDispositivo> findByLojaIdAndClienteLojaIdAndAtivoTrue(Long lojaId, Long clienteLojaId);

    List<PushDispositivo> findByClienteLojaId(Long clienteLojaId);

    List<PushDispositivo> findByLojaIdAndAtivoTrueAndAceitaMarketingTrue(Long lojaId);
}
