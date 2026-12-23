package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DfeControleNsuRepository extends JpaRepository<DfeControleNsu, Long> {

    Optional<DfeControleNsu> findByEmpresaIdAndAmbiente(Long empresaId, AmbienteFiscal ambiente);

    /** Serializa as consultas da mesma empresa+ambiente (e, com elas, a gravação dos documentos e do último NSU). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM DfeControleNsu c WHERE c.empresaId = :empresaId AND c.ambiente = :ambiente")
    Optional<DfeControleNsu> buscarParaAtualizar(@Param("empresaId") Long empresaId, @Param("ambiente") AmbienteFiscal ambiente);

    List<DfeControleNsu> findByAgendamentoAtivoTrueOrderByIdAsc();

    /** Cria a linha se não existir, sem estourar a chave única quando duas consultas chegam juntas. */
    @Modifying
    @Query(value = """
            INSERT IGNORE INTO dfe_controle_nsu
                (empresa_id, ambiente, ultimo_nsu, agendamento_ativo, data_criacao, data_atualizacao)
            VALUES (:empresaId, :ambiente, '000000000000000', FALSE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
            """, nativeQuery = true)
    void garantir(@Param("empresaId") Long empresaId, @Param("ambiente") String ambiente);
}
