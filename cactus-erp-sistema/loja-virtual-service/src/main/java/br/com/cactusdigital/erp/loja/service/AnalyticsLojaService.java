package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.AnalyticsLojaResponse;
import br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Indicadores de venda de uma loja. Venda = pedido pago no período e não cancelado nem devolvido. */
@Service
@RequiredArgsConstructor
public class AnalyticsLojaService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final List<SituacaoPedido> VENDIDOS = List.of(
            SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO, SituacaoPedido.ENVIADO, SituacaoPedido.ENTREGUE);

    private final EntityManager em;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public AnalyticsLojaResponse calcular(Long lojaId, LocalDate de, LocalDate ate) {
        escopo.exigir(lojaId);
        LocalDate fim = ate != null ? ate : LocalDate.now(FUSO);
        LocalDate inicio = de != null ? de : fim.minusDays(29);
        if (fim.isBefore(inicio) || ChronoUnit.DAYS.between(inicio, fim) > 365) {
            throw new BusinessException(LojaVirtualErrorCode.PERIODO_INVALIDO);
        }
        Instant desde = inicio.atStartOfDay(FUSO).toInstant();
        Instant antesDe = fim.plusDays(1).atStartOfDay(FUSO).toInstant();

        Map<LocalDate, AnalyticsLojaResponse.Dia> dias = new TreeMap<>();
        BigDecimal faturamento = BigDecimal.ZERO;
        long pagos = 0;
        List<Object[]> vendas = em.createQuery("""
                select p.dataPagamento, p.valorTotal from Pedido p
                where p.lojaId = :loja and p.situacao in :vendidos
                  and p.dataPagamento >= :desde and p.dataPagamento < :antes
                """, Object[].class)
                .setParameter("loja", lojaId).setParameter("vendidos", VENDIDOS)
                .setParameter("desde", desde).setParameter("antes", antesDe)
                .getResultList();
        for (Object[] venda : vendas) {
            LocalDate dia = LocalDate.ofInstant((Instant) venda[0], FUSO);
            BigDecimal valor = (BigDecimal) venda[1];
            faturamento = faturamento.add(valor);
            pagos++;
            dias.merge(dia, new AnalyticsLojaResponse.Dia(dia, valor, 1),
                    (a, b) -> new AnalyticsLojaResponse.Dia(dia, a.faturamento().add(b.faturamento()), a.pedidos() + 1));
        }

        // Devolução parcial mantém o pedido vendido: o que voltou sai do faturamento do dia do pagamento.
        List<Object[]> devolvidos = em.createQuery("""
                select p.dataPagamento,
                       i.valorTotal * di.quantidade / i.quantidade
                           * (p.valorSubtotal - coalesce(p.valorDesconto, 0)) / p.valorSubtotal
                from DevolucaoItem di, Devolucao d, ItemPedido i join i.pedido p
                where d.id = di.devolucaoId and i.id = di.itemPedidoId and d.situacao = :concluida
                  and d.formaReembolso <> br.com.cactusdigital.erp.loja.entity.FormaReembolso.TROCA
                  and p.lojaId = :loja and p.situacao in :vendidos
                  and p.dataPagamento >= :desde and p.dataPagamento < :antes
                """, Object[].class)
                .setParameter("concluida", SituacaoDevolucao.CONCLUIDA)
                .setParameter("loja", lojaId).setParameter("vendidos", VENDIDOS)
                .setParameter("desde", desde).setParameter("antes", antesDe)
                .getResultList();
        for (Object[] devolvido : devolvidos) {
            LocalDate dia = LocalDate.ofInstant((Instant) devolvido[0], FUSO);
            BigDecimal valor = new BigDecimal(devolvido[1].toString()).setScale(2, RoundingMode.HALF_UP);
            faturamento = faturamento.subtract(valor);
            dias.computeIfPresent(dia, (k, d) -> new AnalyticsLojaResponse.Dia(dia, d.faturamento().subtract(valor), d.pedidos()));
        }

        long carrinhos = em.createQuery("""
                select count(c) from Carrinho c
                where c.lojaId = :loja and c.dataCriacao >= :desde and c.dataCriacao < :antes
                  and (c.situacao = :finalizado or size(c.itens) > 0)
                """, Long.class)
                .setParameter("loja", lojaId).setParameter("desde", desde).setParameter("antes", antesDe)
                .setParameter("finalizado", SituacaoCarrinho.FINALIZADO)
                .getSingleResult();
        long finalizados = em.createQuery("""
                select count(c) from Carrinho c
                where c.lojaId = :loja and c.dataCriacao >= :desde and c.dataCriacao < :antes
                  and c.situacao = :finalizado
                """, Long.class)
                .setParameter("loja", lojaId).setParameter("desde", desde).setParameter("antes", antesDe)
                .setParameter("finalizado", SituacaoCarrinho.FINALIZADO)
                .getSingleResult();

        return new AnalyticsLojaResponse(
                inicio, fim, faturamento, pagos,
                pagos == 0 ? BigDecimal.ZERO : faturamento.divide(BigDecimal.valueOf(pagos), 2, RoundingMode.HALF_UP),
                contarPedidos(lojaId, SituacaoPedido.CANCELADO, desde, antesDe),
                contarPedidos(lojaId, SituacaoPedido.DEVOLVIDO, desde, antesDe),
                carrinhos, finalizados,
                carrinhos == 0 ? BigDecimal.ZERO
                        : BigDecimal.valueOf(finalizados * 100).divide(BigDecimal.valueOf(carrinhos), 1, RoundingMode.HALF_UP),
                List.copyOf(dias.values()),
                maisVendidos(lojaId, desde, antesDe));
    }

    /** Pedidos criados no período que terminaram na situação informada. */
    private long contarPedidos(Long lojaId, SituacaoPedido situacao, Instant desde, Instant antes) {
        return em.createQuery("""
                select count(p) from Pedido p
                where p.lojaId = :loja and p.situacao = :situacao and p.dataCriacao >= :desde and p.dataCriacao < :antes
                """, Long.class)
                .setParameter("loja", lojaId).setParameter("situacao", situacao)
                .setParameter("desde", desde).setParameter("antes", antes)
                .getSingleResult();
    }

    /** Dez maiores por valor, já descontado o que voltou em devolução parcial (quantidade e valor). */
    private List<AnalyticsLojaResponse.Produto> maisVendidos(Long lojaId, Instant desde, Instant antes) {
        Map<String, Object[]> devolvidos = em.createQuery("""
                select i.skuSnapshot, sum(di.quantidade), sum(i.valorTotal * di.quantidade / i.quantidade)
                from DevolucaoItem di, Devolucao d, ItemPedido i join i.pedido p
                where d.id = di.devolucaoId and i.id = di.itemPedidoId and d.situacao = :concluida
                  and d.formaReembolso <> br.com.cactusdigital.erp.loja.entity.FormaReembolso.TROCA
                  and p.lojaId = :loja and p.situacao in :vendidos
                  and p.dataPagamento >= :desde and p.dataPagamento < :antes
                group by i.skuSnapshot
                """, Object[].class)
                .setParameter("concluida", SituacaoDevolucao.CONCLUIDA)
                .setParameter("loja", lojaId).setParameter("vendidos", VENDIDOS)
                .setParameter("desde", desde).setParameter("antes", antes)
                .getResultStream()
                .collect(Collectors.toMap(l -> (String) l[0], l -> l));

        // sem limite na consulta: a devolução pode mudar a ordem
        return em.createQuery("""
                select i.skuSnapshot, max(i.nomeSnapshot), sum(i.quantidade), sum(i.valorTotal) from ItemPedido i
                where i.pedido.lojaId = :loja and i.pedido.situacao in :vendidos
                  and i.pedido.dataPagamento >= :desde and i.pedido.dataPagamento < :antes
                group by i.skuSnapshot
                """, Object[].class)
                .setParameter("loja", lojaId).setParameter("vendidos", VENDIDOS)
                .setParameter("desde", desde).setParameter("antes", antes)
                .getResultStream()
                .map(l -> {
                    BigDecimal quantidade = (BigDecimal) l[2];
                    BigDecimal valor = (BigDecimal) l[3];
                    Object[] devolvido = devolvidos.get((String) l[0]);
                    if (devolvido != null) {
                        quantidade = quantidade.subtract(new BigDecimal(devolvido[1].toString()));
                        valor = valor.subtract(new BigDecimal(devolvido[2].toString()).setScale(2, RoundingMode.HALF_UP));
                    }
                    return new AnalyticsLojaResponse.Produto((String) l[0], (String) l[1], quantidade, valor);
                })
                .filter(p -> p.quantidade().signum() > 0)
                .sorted(Comparator.comparing(AnalyticsLojaResponse.Produto::valor).reversed()
                        .thenComparing(AnalyticsLojaResponse.Produto::sku))
                .limit(10)
                .toList();
    }
}
