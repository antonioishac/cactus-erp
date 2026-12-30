package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.PrevisaoRupturaResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Média de consumo por dia da semana, projetada sobre o disponível. Não há sazonalidade anual nem
 * tendência. Dias inteiros em falta, sem venda, ficam fora da média (não são "venda zero").
 */
final class PrevisaoRuptura {

    static final int HORIZONTE_DIAS = 180;

    private PrevisaoRuptura() {
    }

    /**
     * Reconstrói o saldo de trás para a frente e devolve os dias que começaram e terminaram sem estoque e sem venda.
     *
     * @param saldoAtual quantidade física hoje
     * @param variacao   quanto o saldo mudou em cada dia (inclui hoje)
     */
    static Set<LocalDate> diasEmFalta(BigDecimal saldoAtual, Map<LocalDate, BigDecimal> variacao,
            Map<LocalDate, BigDecimal> consumo, LocalDate inicio, LocalDate hoje) {
        BigDecimal fim = saldoAtual;
        for (Map.Entry<LocalDate, BigDecimal> e : variacao.entrySet()) {
            if (!e.getKey().isBefore(hoje)) {
                fim = fim.subtract(e.getValue());
            }
        }
        Set<LocalDate> falta = new HashSet<>();
        for (LocalDate dia = hoje.minusDays(1); !dia.isBefore(inicio); dia = dia.minusDays(1)) {
            BigDecimal comeco = fim.subtract(variacao.getOrDefault(dia, BigDecimal.ZERO));
            if (comeco.signum() <= 0 && fim.signum() <= 0
                    && consumo.getOrDefault(dia, BigDecimal.ZERO).signum() <= 0) {
                falta.add(dia);
            }
            fim = comeco;
        }
        return falta;
    }

    /**
     * @param consumo consumo líquido por dia, só dias anteriores a {@code hoje}
     * @param inicio  primeiro dia observável (início da janela ou primeiro movimento do produto)
     * @param emFalta  dias sem estoque, ignorados na média
     * @param aCaminho quantidade pedida e não recebida (zero se não houver)
     * @param chegada  previsão de entrega; nula ou vencida conta a partir de hoje
     */
    static PrevisaoRupturaResponse prever(Long produtoId, BigDecimal disponivel, Map<LocalDate, BigDecimal> consumo,
            LocalDate inicio, LocalDate hoje, Set<LocalDate> emFalta, BigDecimal aCaminho, LocalDate chegada) {
        int observados = 0;
        LocalDate entrega = chegada == null || chegada.isBefore(hoje) ? hoje : chegada;
        int comVenda = 0;
        BigDecimal total = BigDecimal.ZERO;
        Map<DayOfWeek, BigDecimal> soma = new EnumMap<>(DayOfWeek.class);
        Map<DayOfWeek, Integer> dias = new EnumMap<>(DayOfWeek.class);
        for (LocalDate dia = inicio; dia.isBefore(hoje); dia = dia.plusDays(1)) {
            if (emFalta.contains(dia)) {
                continue;
            }
            observados++;
            BigDecimal quantidade = consumo.getOrDefault(dia, BigDecimal.ZERO).max(BigDecimal.ZERO);
            if (quantidade.signum() > 0) {
                comVenda++;
            }
            total = total.add(quantidade);
            soma.merge(dia.getDayOfWeek(), quantidade, BigDecimal::add);
            dias.merge(dia.getDayOfWeek(), 1, Integer::sum);
        }
        if (observados < 14 || comVenda < 4) {
            return new PrevisaoRupturaResponse(produtoId, null, null, "INSUFICIENTE", observados, comVenda);
        }
        String confianca = observados >= 56 && comVenda >= 12 && comVenda * 10 >= observados * 3 ? "ALTA"
                : observados >= 28 && comVenda >= 8 ? "MEDIA" : "BAIXA";
        // com menos de 4 semanas há amostras de menos para separar por dia da semana
        boolean porDiaDaSemana = observados >= 28;
        BigDecimal media = total.divide(BigDecimal.valueOf(observados), 6, RoundingMode.HALF_UP);
        BigDecimal saldo = disponivel.max(BigDecimal.ZERO);
        BigDecimal acumulado = BigDecimal.ZERO;
        for (int n = 0; n <= HORIZONTE_DIAS; n++) {
            LocalDate dia = hoje.plusDays(n);
            DayOfWeek semana = dia.getDayOfWeek();
            if (dia.equals(entrega)) {
                saldo = saldo.add(aCaminho);
            }
            // dia da semana sem nenhuma observação (sempre em falta) cai na média geral
            acumulado = acumulado.add(porDiaDaSemana && dias.containsKey(semana)
                    ? soma.get(semana).divide(BigDecimal.valueOf(dias.get(semana)), 6, RoundingMode.HALF_UP)
                    : media);
            if (saldo.signum() == 0 || acumulado.compareTo(saldo) > 0) {
                return new PrevisaoRupturaResponse(produtoId, n, dia, confianca, observados, comVenda);
            }
        }
        return new PrevisaoRupturaResponse(produtoId, null, null, confianca, observados, comVenda);
    }
}
