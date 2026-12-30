package br.com.cactusdigital.erp.financeiro.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import br.com.cactusdigital.erp.financeiro.entity.MovimentoCaixaBanco;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovimentoCaixaBancoRepository extends JpaRepository<MovimentoCaixaBanco, Long> {

    @Query("""
            SELECT new br.com.cactusdigital.erp.financeiro.dto.FaltaCaixaResponse(m.id, c.nome, m.dataMovimento, m.valor)
            FROM MovimentoCaixaBanco m, ContaBancaria c
            WHERE c.id = m.contaBancariaId AND c.empresaId = :empresaId
              AND m.origemTipo = br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa.CONFERENCIA_CAIXA_PDV
              AND m.tipoMovimento = br.com.cactusdigital.erp.financeiro.entity.TipoMovimentoCaixa.SAIDA
              AND m.dataMovimento >= :inicio
            ORDER BY m.dataMovimento DESC, m.id DESC
            """)
    List<br.com.cactusdigital.erp.financeiro.dto.FaltaCaixaResponse> faltasDeCaixa(
            @Param("empresaId") Long empresaId, @Param("inicio") java.time.LocalDate inicio);

    Page<MovimentoCaixaBanco> findByContaBancariaIdOrderByDataMovimentoDescIdDesc(Long contaBancariaId, Pageable pageable);

    /** Usado por {@code ConciliacaoBancariaService} — candidatos a match automático/lista de pendências. */
    List<MovimentoCaixaBanco> findByContaBancariaIdAndConciliadoFalse(Long contaBancariaId);

    boolean existsByOrigemTipoAndOrigemId(br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa origemTipo, Long origemId);
}
