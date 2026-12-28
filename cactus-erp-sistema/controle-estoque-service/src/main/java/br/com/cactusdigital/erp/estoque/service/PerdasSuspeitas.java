package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.PerdaSuspeitaResponse;
import br.com.cactusdigital.erp.estoque.entity.DirecaoAjuste;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Falta recorrente: pelo menos {@code minimo} perdas ou ajustes para menos no mesmo produto, turno ou depósito.
 * Sobras (ajustes para mais) abatem a falta do produto; se anulam, é erro de contagem e não aparece. O turno é o
 * da hora do registro, não necessariamente o da perda.
 */
final class PerdasSuspeitas {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    private PerdasSuspeitas() {
    }

    private static final class Grupo {
        Long produtoId;
        String chave;
        int ocorrencias;
        final Set<Long> produtos = new HashSet<>();
        BigDecimal quantidade = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
    }

    /** Linhas de {@code InsightsEstoqueRepository.ajustesEPerdas}. */
    static List<PerdaSuspeitaResponse> analisar(List<Object[]> linhas, int minimo) {
        Map<Long, Grupo> porProduto = new LinkedHashMap<>();
        Map<String, Grupo> porTurno = new LinkedHashMap<>();
        Map<Long, Grupo> porDeposito = new LinkedHashMap<>();
        Map<Long, BigDecimal> sobras = new HashMap<>();
        for (Object[] l : linhas) {
            Long produtoId = (Long) l[0];
            BigDecimal quantidade = (BigDecimal) l[5];
            BigDecimal valor = l[6] == null ? BigDecimal.ZERO : quantidade.multiply((BigDecimal) l[6]);
            if (l[3] == TipoMovimentoEstoque.AJUSTE && l[4] == DirecaoAjuste.ACRESCIMO) {
                sobras.merge(produtoId, quantidade, BigDecimal::add);
                continue;
            }
            Grupo produto = porProduto.computeIfAbsent(produtoId, k -> new Grupo());
            produto.produtoId = produtoId;
            somar(produto, produtoId, quantidade, valor);
            Grupo deposito = porDeposito.computeIfAbsent((Long) l[1], k -> new Grupo());
            deposito.chave = (String) l[2];
            somar(deposito, produtoId, quantidade, valor);
            String turno = turno((Instant) l[7]);
            Grupo porHora = porTurno.computeIfAbsent(turno, k -> new Grupo());
            porHora.chave = turno;
            somar(porHora, produtoId, quantidade, valor);
        }

        List<PerdaSuspeitaResponse> resultado = new ArrayList<>();
        for (Grupo g : porProduto.values()) {
            BigDecimal liquida = g.quantidade.subtract(sobras.getOrDefault(g.produtoId, BigDecimal.ZERO));
            if (g.ocorrencias < minimo || liquida.signum() <= 0) {
                continue;
            }
            // valor proporcional à falta que sobrou depois de abater as sobras
            BigDecimal valor = g.valor.multiply(liquida).divide(g.quantidade, 2, RoundingMode.HALF_UP);
            resultado.add(new PerdaSuspeitaResponse("PRODUTO", g.produtoId, null, g.ocorrencias, 1, liquida, valor));
        }
        adicionar(resultado, "TURNO", porTurno.values(), minimo);
        adicionar(resultado, "DEPOSITO", porDeposito.values(), minimo);
        resultado.sort(Comparator.comparingInt(PerdaSuspeitaResponse::ocorrencias).reversed()
                .thenComparing(PerdaSuspeitaResponse::valor, Comparator.reverseOrder()));
        return resultado;
    }

    private static void somar(Grupo grupo, Long produtoId, BigDecimal quantidade, BigDecimal valor) {
        grupo.ocorrencias++;
        grupo.produtos.add(produtoId);
        grupo.quantidade = grupo.quantidade.add(quantidade);
        grupo.valor = grupo.valor.add(valor);
    }

    private static void adicionar(List<PerdaSuspeitaResponse> resultado, String dimensao, Collection<Grupo> grupos,
            int minimo) {
        for (Grupo g : grupos) {
            if (g.ocorrencias >= minimo) {
                resultado.add(new PerdaSuspeitaResponse(dimensao, null, g.chave, g.ocorrencias, g.produtos.size(),
                        null, g.valor.setScale(2, RoundingMode.HALF_UP)));
            }
        }
    }

    private static String turno(Instant instante) {
        int hora = instante.atZone(ZONA).getHour();
        return hora >= 6 && hora < 12 ? "Manhã (6h-12h)" : hora >= 12 && hora < 18 ? "Tarde (12h-18h)" : "Noite (18h-6h)";
    }
}
