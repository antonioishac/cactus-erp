package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.CartaoToken;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CartaoTokenRepository extends JpaRepository<CartaoToken, Long> {

    Optional<CartaoToken> findByToken(String token);

    @Modifying
    @Query("DELETE FROM CartaoToken t WHERE t.expiraEm < :limite")
    int apagarExpirados(Instant limite);
}
