package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VarianteProdutoLojaRepository extends JpaRepository<VarianteProdutoLoja, Long> {

    @org.springframework.data.jpa.repository.Query(
            "SELECT v.id FROM VarianteProdutoLoja v WHERE v.produtoLoja.lojaId = :lojaId AND v.produtoErpId IS NOT NULL")
    java.util.List<Long> idsVinculadosAoErp(@org.springframework.data.repository.query.Param("lojaId") Long lojaId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT v FROM VarianteProdutoLoja v WHERE v.produtoLoja.lojaId = :lojaId AND v.produtoErpId IS NULL "
                    + "AND v.situacao = br.com.cactusdigital.erp.common.domain.Situacao.ATIVO ORDER BY v.id")
    java.util.List<VarianteProdutoLoja> semVinculoNoErp(@org.springframework.data.repository.query.Param("lojaId") Long lojaId);

    /** Pares {variante, produto}. */
    @org.springframework.data.jpa.repository.Query("SELECT v.id, v.produtoLoja.id FROM VarianteProdutoLoja v WHERE v.id IN :ids")
    java.util.List<Object[]> produtosDasVariantes(
            @org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);

    /** Evita carregar o produto (lazy) só para saber a loja. */
    @org.springframework.data.jpa.repository.Query("SELECT v.produtoLoja.lojaId FROM VarianteProdutoLoja v WHERE v.id = :id")
    Long lojaDaVariante(@org.springframework.data.repository.query.Param("id") Long id);

    boolean existsByProdutoLoja_LojaIdAndProdutoErpIdAndIdNot(Long lojaId, Long produtoErpId, Long id);


    boolean existsByProdutoLoja_LojaIdAndSku(Long lojaId, String sku);

    java.util.List<VarianteProdutoLoja> findByProdutoLoja_IdAndSituacaoOrderById(
            Long produtoLojaId, br.com.cactusdigital.erp.common.domain.Situacao situacao);

    boolean existsByProdutoLoja_LojaIdAndSkuAndIdNot(Long lojaId, String sku, Long id);

    /**
     * Lock pessimista pra serializar concorrência sobre {@code estoqueQuantidade}/
     * {@code estoqueReservado} — mesmo critério de dinheiro já usado em
     * {@code financeiro-service.ContaBancariaRepository#buscarParaAtualizarSaldo}: sem
     * isso, dois carrinhos concorrentes poderiam ambos passar na checagem de
     * disponibilidade pra mesma variante (lost-update). Usado só dentro de
     * {@code VarianteProdutoLojaService}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VarianteProdutoLoja v WHERE v.id = :id")
    Optional<VarianteProdutoLoja> buscarParaAtualizarEstoque(@Param("id") Long id);
}
