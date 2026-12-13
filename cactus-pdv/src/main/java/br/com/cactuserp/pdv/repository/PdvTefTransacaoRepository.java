package br.com.cactuserp.pdv.repository;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.StatusTef;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PdvTefTransacaoRepository extends JpaRepository<PdvTefTransacao, Long> {

    Optional<PdvTefTransacao> findByReferencia(String referencia);

    List<PdvTefTransacao> findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(Long idCupom);

    List<PdvTefTransacao> findByIdPdvVendaCabecalhoAndSequenciaOrderByTentativaDesc(Long idCupom, Integer sequencia);

    List<PdvTefTransacao> findBySituacaoInAndDataAtualizacaoBefore(Collection<StatusTef> situacoes, LocalDateTime limite);

    long countBySituacaoIn(Collection<StatusTef> situacoes);

    /** Última transação do caixa em uma das situações (reimpressão do último comprovante). */
    Optional<PdvTefTransacao> findFirstByIdPdvCaixaAndSituacaoInOrderByIdDesc(Long idCaixa, Collection<StatusTef> situacoes);

    /** Transações do caixa criadas no intervalo (lista "transações do dia"). */
    List<PdvTefTransacao> findByIdPdvCaixaAndDataCriacaoBetweenOrderByIdDesc(Long idCaixa, LocalDateTime inicio, LocalDateTime fim);
}
