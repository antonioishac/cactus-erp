package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ExportacaoRelatorioRepository extends JpaRepository<ExportacaoRelatorio, Long> {

    /** Sem o conteúdo do arquivo. */
    interface Resumo {
        Long getId();

        String getModelo();

        ReportFormat getFormato();

        ExportacaoRelatorio.Frequencia getFrequencia();

        ExportacaoRelatorio.Situacao getSituacao();

        Instant getGeradoEm();

        Instant getProximaExecucao();

        String getErro();
    }

    List<Resumo> findByEmpresaIdAndUsuarioIdOrderByIdDesc(Long empresaId, Long usuarioId);

    Optional<ExportacaoRelatorio> findByIdAndEmpresaIdAndUsuarioId(Long id, Long empresaId, Long usuarioId);

    long countByEmpresaIdAndUsuarioId(Long empresaId, Long usuarioId);

    @Query("select e.id from ExportacaoRelatorio e where e.proximaExecucao <= ?1 order by e.proximaExecucao limit 10")
    List<Long> vencidas(Instant agora);

    void deleteByFrequenciaIsNullAndGeradoEmBefore(Instant limite);
}
