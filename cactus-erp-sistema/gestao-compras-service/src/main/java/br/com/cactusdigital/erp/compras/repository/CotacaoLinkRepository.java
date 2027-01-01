package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.CotacaoLink;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CotacaoLinkRepository extends JpaRepository<CotacaoLink, Long> {

    Optional<CotacaoLink> findByTokenHash(String tokenHash);

    List<CotacaoLink> findByFornecedorCotacaoIdAndRevogadoEmIsNull(Long fornecedorCotacaoId);

    void deleteByFornecedorCotacaoId(Long fornecedorCotacaoId);

    /** Só o id da cotação, para travá-la antes de carregar qualquer entidade. */
    @Query("SELECT l.fornecedorCotacao.cotacao.id FROM CotacaoLink l WHERE l.tokenHash = :hash")
    Optional<Long> cotacaoDoToken(@Param("hash") String hash);
}
