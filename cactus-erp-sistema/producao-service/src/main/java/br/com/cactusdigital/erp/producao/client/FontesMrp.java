package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Leituras do MRP em estoque, vendas e compras. O que não puder ser lido vira aviso, exceto o saldo. */
public interface FontesMrp {

    /** Demanda dos pedidos de venda em aberto e os ids das vendas em rascunho (que já têm reserva). */
    record Demanda(Map<Long, BigDecimal> porProduto, Set<Long> vendasRascunho) {
    }

    Demanda pedidosVenda(Long empresaId, List<String> avisos);

    /** Maior entre estoque mínimo e ponto de pedido, somado entre os depósitos. */
    Map<Long, BigDecimal> minimos(Long empresaId, List<String> avisos);

    /** Disponível, devolvendo as reservas das vendas e ordens que já entram como demanda. */
    Map<Long, BigDecimal> disponiveis(Long empresaId, Collection<Long> produtoIds, Set<Long> vendas, Set<Long> ordens,
            List<String> avisos);

    /** Pedidos de compra pendentes mais requisições ainda abertas. */
    Map<Long, BigDecimal> comprasPendentes(Long empresaId, List<String> avisos);
}
