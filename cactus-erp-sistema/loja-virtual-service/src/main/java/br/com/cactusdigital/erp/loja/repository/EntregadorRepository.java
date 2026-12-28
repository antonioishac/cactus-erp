package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Entregador;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntregadorRepository extends JpaRepository<Entregador, Long> {

    List<Entregador> findByLojaIdOrderByNome(Long lojaId);

    Optional<Entregador> findByTokenHash(String tokenHash);
}
