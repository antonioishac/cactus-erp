package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.AnalyticsLojaResponse;
import br.com.cactusdigital.erp.loja.dto.PainelLojaResponse;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** O que pede ação do lojista agora (fila de pedidos, devoluções, avaliações, estoque) + período anterior para comparar. */
@Service
@RequiredArgsConstructor
public class PainelLojaService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    /** Disponível até este valor entra em "estoque baixo". */
    static final BigDecimal LIMITE_ESTOQUE_BAIXO = BigDecimal.valueOf(5);

    private final EntityManager em;
    private final EscopoLoja escopo;
    private final AnalyticsLojaService analytics;

    @Transactional(readOnly = true)
    public PainelLojaResponse calcular(Long lojaId, LocalDate de, LocalDate ate) {
        escopo.exigir(lojaId);
        LocalDate fim = ate != null ? ate : LocalDate.now(FUSO);
        LocalDate inicio = de != null ? de : fim.minusDays(29);
        long dias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        AnalyticsLojaResponse anterior = analytics.calcular(lojaId, inicio.minusDays(dias), inicio.minusDays(1));

        Map<SituacaoPedido, Long> porSituacao = new EnumMap<>(SituacaoPedido.class);
        for (Object[] linha : em.createQuery(
                "select p.situacao, count(p) from Pedido p where p.lojaId = :loja group by p.situacao", Object[].class)
                .setParameter("loja", lojaId).getResultList()) {
            porSituacao.put((SituacaoPedido) linha[0], (Long) linha[1]);
        }
        long devolucoes = em.createQuery(
                "select count(d) from Devolucao d where d.lojaId = :loja and d.situacao = :s", Long.class)
                .setParameter("loja", lojaId).setParameter("s", SituacaoDevolucao.SOLICITADA).getSingleResult();
        long avaliacoes = em.createQuery("""
                select count(a) from AvaliacaoProduto a
                where a.lojaId = :loja and a.resposta is null and a.oculta = false
                """, Long.class).setParameter("loja", lojaId).getSingleResult();
        long baixo = contarVariantes(lojaId, "v.estoqueQuantidade - v.estoqueReservado > 0 and v.estoqueQuantidade - v.estoqueReservado <= :limite");
        long zerado = contarVariantes(lojaId, "v.estoqueQuantidade - v.estoqueReservado <= 0");
        long semImagem = em.createQuery("""
                select count(p) from ProdutoLoja p
                where p.lojaId = :loja and p.situacao = :ativo
                  and not exists (select 1 from ImagemProdutoLoja i where i.produtoLojaId = p.id)
                """, Long.class).setParameter("loja", lojaId).setParameter("ativo", Situacao.ATIVO).getSingleResult();

        return new PainelLojaResponse(
                porSituacao.getOrDefault(SituacaoPedido.AGUARDANDO_PAGAMENTO, 0L),
                porSituacao.getOrDefault(SituacaoPedido.PAGO, 0L),
                porSituacao.getOrDefault(SituacaoPedido.EM_SEPARACAO, 0L),
                porSituacao.getOrDefault(SituacaoPedido.ENVIADO, 0L),
                devolucoes, avaliacoes, baixo, zerado, semImagem,
                anterior.faturamento(), anterior.pedidosPagos());
    }

    private long contarVariantes(Long lojaId, String condicao) {
        var consulta = em.createQuery("""
                select count(v) from VarianteProdutoLoja v join v.produtoLoja p
                where p.lojaId = :loja and p.situacao = :ativo and v.situacao = :ativo and
                """ + condicao, Long.class)
                .setParameter("loja", lojaId).setParameter("ativo", Situacao.ATIVO);
        if (condicao.contains(":limite")) {
            consulta.setParameter("limite", LIMITE_ESTOQUE_BAIXO);
        }
        return consulta.getSingleResult();
    }
}
