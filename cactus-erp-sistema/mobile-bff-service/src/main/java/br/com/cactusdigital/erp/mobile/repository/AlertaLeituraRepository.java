package br.com.cactusdigital.erp.mobile.repository;

import br.com.cactusdigital.erp.mobile.entity.AlertaLeitura;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertaLeituraRepository extends JpaRepository<AlertaLeitura, Long> {

    boolean existsByAlertaIdAndUsuarioId(Long alertaId, Long usuarioId);

    @Query("select l.alertaId from AlertaLeitura l where l.usuarioId = :usuarioId and l.alertaId in :alertaIds")
    List<Long> alertasLidos(@Param("usuarioId") Long usuarioId, @Param("alertaIds") Collection<Long> alertaIds);

    @Modifying
    @Query("delete from AlertaLeitura l where l.alertaId in :alertaIds")
    void apagarDosAlertas(@Param("alertaIds") Collection<Long> alertaIds);
}
