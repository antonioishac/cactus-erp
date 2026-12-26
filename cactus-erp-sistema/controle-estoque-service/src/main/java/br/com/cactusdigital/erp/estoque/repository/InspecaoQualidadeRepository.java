package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.InspecaoQualidade;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface InspecaoQualidadeRepository extends JpaRepository<InspecaoQualidade, Long> {

    boolean existsByBloqueioIdAndSituacao(Long bloqueioId, SituacaoInspecao situacao);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InspecaoQualidade i where i.id = :id")
    Optional<InspecaoQualidade> travar(Long id);

    List<InspecaoQualidade> findByOrigemTipoInAndOrigemIdAndProdutoIdAndDepositoId(
            Collection<OrigemMovimentoEstoque> origens, Long origemId, Long produtoId, Long depositoId);

    @Query("select i from InspecaoQualidade i where i.empresaId = :empresaId and (:situacao is null or i.situacao = :situacao)")
    Page<InspecaoQualidade> buscar(Long empresaId, SituacaoInspecao situacao, Pageable pageable);
}
