package br.com.cactusdigital.erp.contabilidade.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RegraContabilizacaoRepository
        extends JpaRepository<RegraContabilizacao, Long>, JpaSpecificationExecutor<RegraContabilizacao> {

    boolean existsByEmpresaIdAndEvento(Long empresaId, EventoContabil evento);

    Optional<RegraContabilizacao> findByEmpresaIdAndEventoAndSituacao(Long empresaId, EventoContabil evento, Situacao situacao);
}
