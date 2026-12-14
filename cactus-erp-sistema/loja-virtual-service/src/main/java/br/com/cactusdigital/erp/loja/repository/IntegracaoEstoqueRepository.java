package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.IntegracaoEstoque;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoEstoque;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IntegracaoEstoqueRepository extends JpaRepository<IntegracaoEstoque, Long> {

    Optional<IntegracaoEstoque> findByItemPedidoIdAndTipo(Long itemPedidoId, TipoIntegracaoEstoque tipo);

    List<IntegracaoEstoque> findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao situacao);

    List<IntegracaoEstoque> findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(Long lojaId, SituacaoIntegracao situacao);

    long countByLojaIdAndSituacaoNot(Long lojaId, SituacaoIntegracao situacao);

    /** Vendido online e ainda não baixado no ERP: precisa sair do saldo que o ERP informa. */
    @Query("""
            SELECT COALESCE(SUM(i.quantidade), 0) FROM IntegracaoEstoque i
            WHERE i.varianteId = :varianteId
              AND i.tipo = br.com.cactusdigital.erp.loja.entity.TipoIntegracaoEstoque.SAIDA
              AND i.situacao <> br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao.ENVIADO
            """)
    BigDecimal saidasPendentes(@Param("varianteId") Long varianteId);
}
