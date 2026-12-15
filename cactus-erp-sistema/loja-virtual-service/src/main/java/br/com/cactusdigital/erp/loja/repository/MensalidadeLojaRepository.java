package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.MensalidadeLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MensalidadeLojaRepository extends JpaRepository<MensalidadeLoja, Long> {

    boolean existsByLojaIdAndCompetencia(Long lojaId, String competencia);

    boolean existsByLojaIdAndSituacaoCobrancaAndVencimentoBefore(Long lojaId, SituacaoMensalidade situacao, LocalDate data);

    @Query("select m from MensalidadeLoja m where (:lojaId is null or m.lojaId = :lojaId) "
            + "and (:situacao is null or m.situacaoCobranca = :situacao)")
    Page<MensalidadeLoja> buscar(@Param("lojaId") Long lojaId, @Param("situacao") SituacaoMensalidade situacao, Pageable pageable);

    long countByLojaIdAndSituacaoCobrancaAndVencimentoBefore(Long lojaId, SituacaoMensalidade situacao, LocalDate data);

    List<MensalidadeLoja> findBySituacaoCobrancaAndVencimentoBefore(SituacaoMensalidade situacao, LocalDate data);

    /** Lojas com mensalidade aberta vencida antes da data. */
    @Query("select distinct m.lojaId from MensalidadeLoja m where m.situacaoCobranca = 'ABERTA' and m.vencimento < :data")
    List<Long> lojasComAtrasoAntesDe(@Param("data") LocalDate data);
}
