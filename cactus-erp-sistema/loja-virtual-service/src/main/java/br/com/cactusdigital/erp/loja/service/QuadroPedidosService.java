package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.QuadroPedidosResponse;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pedidos agrupados por situação (kanban). Cada coluna traz os {@value #POR_COLUNA} mais recentes e o total real. */
@Service
@RequiredArgsConstructor
public class QuadroPedidosService {

    static final int POR_COLUNA = 30;
    private static final List<SituacaoPedido> COLUNAS = List.of(
            SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO,
            SituacaoPedido.ENVIADO, SituacaoPedido.ENTREGUE);

    private final EntityManager em;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public QuadroPedidosResponse montar(Long lojaId) {
        Long loja = escopo.resolver(lojaId);
        List<QuadroPedidosResponse.Coluna> colunas = new ArrayList<>();
        for (SituacaoPedido situacao : COLUNAS) {
            String filtro = "p.situacao = :s" + (loja != null ? " and p.lojaId = :loja" : "");
            var totais = em.createQuery("select count(p), coalesce(sum(p.valorTotal), 0) from Pedido p where " + filtro, Object[].class)
                    .setParameter("s", situacao);
            var lista = em.createQuery("select p from Pedido p join fetch p.clienteLoja where " + filtro
                    + " order by p.dataCriacao desc, p.id desc", Pedido.class)
                    .setParameter("s", situacao).setMaxResults(POR_COLUNA);
            if (loja != null) {
                totais.setParameter("loja", loja);
                lista.setParameter("loja", loja);
            }
            Object[] t = totais.getSingleResult();
            // Quantidade de itens em uma consulta só (sem carregar a coleção por pedido).
            List<Pedido> pedidos = lista.getResultList();
            var itens = new java.util.HashMap<Long, Integer>();
            if (!pedidos.isEmpty()) {
                for (Object[] linha : em.createQuery(
                        "select i.pedido.id, count(i) from ItemPedido i where i.pedido.id in :ids group by i.pedido.id", Object[].class)
                        .setParameter("ids", pedidos.stream().map(Pedido::getId).toList()).getResultList()) {
                    itens.put((Long) linha[0], ((Long) linha[1]).intValue());
                }
            }
            colunas.add(new QuadroPedidosResponse.Coluna(situacao, (Long) t[0], new BigDecimal(t[1].toString()),
                    pedidos.stream().map(p -> new QuadroPedidosResponse.Cartao(
                            p.getId(), p.getClienteLoja().getNome(), p.getValorTotal(), itens.getOrDefault(p.getId(), 0),
                            p.getFormaPagamento() != null ? p.getFormaPagamento().name() : null,
                            p.getCodigoRastreio(), p.getDataCriacao(), p.getEtapa(),
                            FreteService.RETIRADA_NA_LOJA.equals(p.getServicoFrete()), p.getTempoEstimadoMin())).toList()));
        }
        return new QuadroPedidosResponse(colunas);
    }
}
