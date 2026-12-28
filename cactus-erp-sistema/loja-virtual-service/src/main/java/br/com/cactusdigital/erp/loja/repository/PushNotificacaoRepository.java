package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushNotificacao;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PushNotificacaoRepository extends JpaRepository<PushNotificacao, Long> {

    boolean existsByDispositivoIdAndChave(Long dispositivoId, String chave);

    List<PushNotificacao> findTop50ByDispositivoIdOrderByIdDesc(Long dispositivoId);

    Optional<PushNotificacao> findByIdAndDispositivoId(Long id, Long dispositivoId);

    List<PushNotificacao> findBySituacaoOrderByIdAsc(SituacaoNotificacao situacao, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from PushNotificacao n where n.dispositivoId = :dispositivoId")
    void apagarDoDispositivo(Long dispositivoId);
}
