package br.com.cactusdigital.erp.loja.repository;

import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** Números de venda por produto, para "mais vendidos" e "quem comprou também comprou". */
@Repository
public class VitrineEstatisticas {

    private final EntityManager em;

    public VitrineEstatisticas(EntityManager em) {
        this.em = em;
    }

    /** Unidades vendidas (pedidos pagos/enviados/entregues) por produto; produto sem venda fica fora do mapa. */
    public Map<Long, Long> vendidos(Collection<Long> produtoIds) {
        Map<Long, Long> resultado = new HashMap<>();
        if (produtoIds.isEmpty()) {
            return resultado;
        }
        List<?> linhas = em.createQuery("SELECT v.produtoLoja.id, SUM(i.quantidade) FROM ItemPedido i "
                        + "JOIN VarianteProdutoLoja v ON v.id = i.varianteProdutoLojaId "
                        + "WHERE i.pedido.situacao IN :vendas AND v.produtoLoja.id IN :ids GROUP BY v.produtoLoja.id")
                .setParameter("vendas", VitrineBusca.VENDAS).setParameter("ids", produtoIds).getResultList();
        for (Object linha : linhas) {
            Object[] l = (Object[]) linha;
            resultado.put((Long) l[0], ((Number) l[1]).longValue());
        }
        return resultado;
    }

    /** Ids de produtos que aparecem nos mesmos pedidos do produto dado, do mais ao menos frequente. */
    @SuppressWarnings("unchecked")
    public List<Long> compradosJunto(Long lojaId, Collection<Long> produtoIds, int limite) {
        return em.createQuery("SELECT v2.produtoLoja.id FROM ItemPedido i2 "
                        + "JOIN VarianteProdutoLoja v2 ON v2.id = i2.varianteProdutoLojaId "
                        + "WHERE i2.pedido.lojaId = :loja AND i2.pedido.situacao IN :vendas AND v2.produtoLoja.id NOT IN :produtos "
                        + "AND v2.produtoLoja.situacao = :ativo AND i2.pedido.id IN ("
                        + "SELECT i1.pedido.id FROM ItemPedido i1 WHERE i1.varianteProdutoLojaId IN "
                        + "(SELECT v1.id FROM VarianteProdutoLoja v1 WHERE v1.produtoLoja.id IN :produtos)) "
                        + "GROUP BY v2.produtoLoja.id ORDER BY COUNT(DISTINCT i2.pedido.id) DESC, v2.produtoLoja.id")
                .setParameter("loja", lojaId).setParameter("vendas", VitrineBusca.VENDAS).setParameter("produtos", produtoIds)
                .setParameter("ativo", br.com.cactusdigital.erp.common.domain.Situacao.ATIVO)
                .setMaxResults(limite).getResultList();
    }
}
