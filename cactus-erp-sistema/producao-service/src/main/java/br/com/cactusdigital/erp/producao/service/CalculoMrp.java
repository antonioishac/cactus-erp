package br.com.cactusdigital.erp.producao.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Necessidade líquida multinível: os produtos são tratados de pai para filho, então cada um só é
 * netado depois de receber a demanda de todos os pais. Sem faseamento por data.
 */
public final class CalculoMrp {

    /** Ficha do produto: rendimento e consumo bruto de cada insumo por execução. */
    public record Ficha(Long id, BigDecimal rendimento, Map<Long, BigDecimal> itens, boolean produzivel) {
    }

    public record Linha(Long produtoId, Long fichaId, BigDecimal demanda, BigDecimal minimo, BigDecimal disponivel,
            BigDecimal ordensAbertas, BigDecimal comprasPendentes, BigDecimal necessidade) {
    }

    private CalculoMrp() {
    }

    /** Linhas com necessidade positiva; {@code fichaId} nulo significa comprar, preenchido significa produzir. */
    public static List<Linha> calcular(Map<Long, BigDecimal> demanda, Map<Long, BigDecimal> minimo,
            Map<Long, BigDecimal> disponivel, Map<Long, BigDecimal> ordens, Map<Long, BigDecimal> compras,
            Map<Long, Ficha> fichas) {
        Set<Long> raizes = new LinkedHashSet<>(demanda.keySet());
        raizes.addAll(minimo.keySet());
        List<Long> ordem = new ArrayList<>();
        Set<Long> visitados = new HashSet<>();
        raizes.forEach(produto -> visitar(produto, fichas, visitados, ordem));
        Collections.reverse(ordem);

        Map<Long, BigDecimal> bruta = new HashMap<>(demanda);
        List<Linha> linhas = new ArrayList<>();
        for (Long produto : ordem) {
            BigDecimal d = bruta.getOrDefault(produto, BigDecimal.ZERO);
            BigDecimal min = minimo.getOrDefault(produto, BigDecimal.ZERO);
            BigDecimal disp = disponivel.getOrDefault(produto, BigDecimal.ZERO);
            BigDecimal op = ordens.getOrDefault(produto, BigDecimal.ZERO);
            BigDecimal pc = compras.getOrDefault(produto, BigDecimal.ZERO);
            BigDecimal liquida = d.add(min).subtract(disp).subtract(op).subtract(pc).setScale(6, RoundingMode.UP);
            if (liquida.signum() <= 0) {
                continue;
            }
            Ficha ficha = fichas.get(produto);
            if (ficha != null) {
                BigDecimal execucoes = liquida.divide(ficha.rendimento(), MathContext.DECIMAL64);
                ficha.itens().forEach((insumo, consumo) -> bruta.merge(insumo,
                        consumo.multiply(execucoes, MathContext.DECIMAL64), BigDecimal::add));
                if (!ficha.produzivel()) {
                    continue; // montagem na venda: só explode, não gera ordem nem compra do conjunto
                }
            }
            linhas.add(new Linha(produto, ficha == null ? null : ficha.id(), d, min, disp, op, pc, liquida));
        }
        return linhas;
    }

    private static void visitar(Long produto, Map<Long, Ficha> fichas, Set<Long> visitados, List<Long> saida) {
        if (!visitados.add(produto)) {
            return;
        }
        Ficha ficha = fichas.get(produto);
        if (ficha != null) {
            ficha.itens().keySet().forEach(insumo -> visitar(insumo, fichas, visitados, saida));
        }
        saida.add(produto);
    }
}
