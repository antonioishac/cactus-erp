package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.PrevisaoRupturaResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import br.com.cactusdigital.erp.estoque.dto.EstoqueNegativoResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueParadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SugestaoReposicaoResponse;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.InsightsEstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sugestão de reposição e estoque parado. Regra determinística e explicável, sem previsão:
 * consumo diário = consumo líquido do histórico ÷ dias do histórico. Não considera sazonalidade,
 * pedidos de compra em aberto nem o prazo de cada fornecedor (o prazo é um parâmetro único).
 */
@Service
@RequiredArgsConstructor
public class InsightsEstoqueService {

    private static final int FOLGA_ATENCAO_DIAS = 7;

    private final InsightsEstoqueRepository repository;

    @Transactional(readOnly = true)
    public List<SugestaoReposicaoResponse> reposicao(Long empresaId, int diasHistorico, int prazoDias, int coberturaDias) {
        Map<Long, BigDecimal> disponivel = new HashMap<>();
        repository.saldos(empresaId).forEach(l -> disponivel.put((Long) l[0], (BigDecimal) l[1]));

        List<SugestaoReposicaoResponse> resultado = new ArrayList<>();
        for (Object[] linha : repository.consumo(empresaId, Instant.now().minus(diasHistorico, ChronoUnit.DAYS),
                TipoMovimentoEstoque.SAIDA, TipoMovimentoEstoque.DEVOLUCAO, OrigemMovimentoEstoque.ESTORNO_COMPRA,
                List.of(OrigemMovimentoEstoque.ESTORNO_VENDA, OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE))) {
            BigDecimal consumido = (BigDecimal) linha[1];
            if (consumido == null || consumido.signum() <= 0) {
                continue;
            }
            Long produtoId = (Long) linha[0];
            BigDecimal diario = consumido.divide(BigDecimal.valueOf(diasHistorico), 6, RoundingMode.HALF_UP);
            BigDecimal saldo = disponivel.getOrDefault(produtoId, BigDecimal.ZERO).max(BigDecimal.ZERO);
            BigDecimal cobertura = saldo.divide(diario, 1, RoundingMode.DOWN);
            if (cobertura.compareTo(BigDecimal.valueOf(prazoDias + FOLGA_ATENCAO_DIAS)) > 0) {
                continue;
            }
            BigDecimal sugerida = diario.multiply(BigDecimal.valueOf(prazoDias + coberturaDias))
                    .subtract(saldo).setScale(0, RoundingMode.CEILING);
            if (sugerida.signum() <= 0) {
                continue;
            }
            String urgencia = cobertura.compareTo(BigDecimal.valueOf(prazoDias)) <= 0 ? "REPOR_AGORA" : "ATENCAO";
            resultado.add(new SugestaoReposicaoResponse(produtoId, null, saldo,
                    diario.setScale(3, RoundingMode.HALF_UP), cobertura, sugerida, urgencia));
        }
        resultado.sort(Comparator.comparing(SugestaoReposicaoResponse::diasCobertura)
                .thenComparing(SugestaoReposicaoResponse::consumoDiario, Comparator.reverseOrder()));
        return resultado;
    }

    /** Só produtos com consumo na janela; o mais próximo de acabar primeiro. */
    @Transactional(readOnly = true)
    public List<PrevisaoRupturaResponse> ruptura(Long empresaId, int diasHistorico) {
        ZoneId zona = ZoneId.of("America/Sao_Paulo");
        LocalDate hoje = LocalDate.now(zona);
        LocalDate janela = hoje.minusDays(diasHistorico);

        Map<Long, Map<LocalDate, BigDecimal>> consumo = new HashMap<>();
        for (Object[] l : repository.consumoPorHora(empresaId, janela.atStartOfDay(zona).toInstant(),
                TipoMovimentoEstoque.SAIDA, TipoMovimentoEstoque.DEVOLUCAO, OrigemMovimentoEstoque.ESTORNO_COMPRA,
                List.of(OrigemMovimentoEstoque.ESTORNO_VENDA, OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE))) {
            consumo.computeIfAbsent((Long) l[0], k -> new HashMap<>())
                    .merge(LocalDate.ofInstant((Instant) l[1], zona), (BigDecimal) l[2], BigDecimal::add);
        }
        Map<Long, BigDecimal> disponivel = new HashMap<>();
        repository.saldos(empresaId).forEach(l -> disponivel.put((Long) l[0], (BigDecimal) l[1]));
        Map<Long, LocalDate> primeiro = new HashMap<>();
        repository.historico(empresaId, TipoMovimentoEstoque.SAIDA, OrigemMovimentoEstoque.ESTORNO_COMPRA)
                .forEach(l -> primeiro.put((Long) l[0], LocalDate.ofInstant((Instant) l[1], zona)));

        return consumo.entrySet().stream().map(e -> {
            LocalDate inicio = primeiro.getOrDefault(e.getKey(), janela);
            return PrevisaoRuptura.prever(e.getKey(), disponivel.getOrDefault(e.getKey(), BigDecimal.ZERO),
                    e.getValue(), inicio.isAfter(janela) ? inicio : janela, hoje);
        }).sorted(Comparator.comparing(PrevisaoRupturaResponse::diasAteRuptura,
                Comparator.nullsLast(Comparator.<Integer>naturalOrder()))).toList();
    }

    @Transactional(readOnly = true)
    public List<EstoqueNegativoResponse> negativos(Long empresaId) {
        return repository.negativos(empresaId);
    }

    /** Só entra quem já tinha movimento antes do período: mercadoria recém-chegada não é estoque parado. */
    @Transactional(readOnly = true)
    public List<EstoqueParadoResponse> parados(Long empresaId, int dias) {
        Instant inicio = Instant.now().minus(dias, ChronoUnit.DAYS);
        Map<Long, Object[]> historico = new HashMap<>();
        repository.historico(empresaId, TipoMovimentoEstoque.SAIDA, OrigemMovimentoEstoque.ESTORNO_COMPRA)
                .forEach(l -> historico.put((Long) l[0], l));

        List<EstoqueParadoResponse> resultado = new ArrayList<>();
        for (Object[] saldo : repository.saldos(empresaId)) {
            BigDecimal quantidade = (BigDecimal) saldo[2];
            Object[] h = historico.get((Long) saldo[0]);
            if (quantidade.signum() <= 0 || h == null || !((Instant) h[1]).isBefore(inicio)) {
                continue;
            }
            Instant ultimaSaida = (Instant) h[2];
            if (ultimaSaida != null && !ultimaSaida.isBefore(inicio)) {
                continue;
            }
            resultado.add(new EstoqueParadoResponse((Long) saldo[0], null, quantidade,
                    ((BigDecimal) saldo[3]).setScale(2, RoundingMode.HALF_UP), ultimaSaida));
        }
        resultado.sort(Comparator.comparing(EstoqueParadoResponse::valorImobilizado).reversed());
        return resultado;
    }
}
