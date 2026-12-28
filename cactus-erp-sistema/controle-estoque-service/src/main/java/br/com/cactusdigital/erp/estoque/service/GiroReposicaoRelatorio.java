package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.data;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.moeda;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.numero;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.texto;

import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.InsightsEstoqueRepository;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Linhas dos relatórios de reposição e giro (REL-04), sempre da empresa informada. */
@Component
@RequiredArgsConstructor
public class GiroReposicaoRelatorio {

    static final int DIAS_HISTORICO = 90;
    static final int PRAZO_DIAS = 7;
    static final int COBERTURA_DIAS = 30;
    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    private final PontoReposicaoService pontos;
    private final InsightsEstoqueService insights;
    private final InsightsEstoqueRepository repository;

    static List<ColunaRelatorio> colunas(Modelo modelo) {
        ColunaRelatorio produto = texto("produto", "Produto");
        return switch (modelo) {
            case REPOSICAO_ABAIXO_MINIMO -> List.of(produto, texto("deposito", "Depósito"),
                    numero("disponivel", "Disponível", true), numero("minimo", "Mínimo", false),
                    numero("ponto", "Ponto de pedido", false), numero("maximo", "Máximo", false),
                    numero("sugerida", "Sugerido", true));
            case REPOSICAO_SUGESTAO -> List.of(produto, numero("disponivel", "Disponível", true),
                    numero("consumoDiario", "Consumo diário", false), numero("cobertura", "Cobertura (dias)", false),
                    numero("sugerida", "Sugerido", true), texto("urgencia", "Urgência"));
            case REPOSICAO_RUPTURA -> List.of(produto, numero("dias", "Dias até acabar", false),
                    data("dataRuptura", "Previsão"), texto("confianca", "Confiança"),
                    numero("observados", "Dias observados", false), numero("comVenda", "Dias com saída", false));
            case GIRO_PARADOS -> List.of(produto, numero("quantidade", "Quantidade", true),
                    moeda("valor", "Valor parado", true).comoSigilosa(), data("ultimaSaida", "Última saída"),
                    texto("acao", "Ação sugerida"), texto("motivo", "Motivo"));
            case GIRO_VENDIDOS -> List.of(produto, numero("quantidade", "Saídas", true),
                    moeda("valor", "Saídas ao custo atual", true).comoSigilosa(), texto("abc", "ABC"),
                    texto("xyz", "XYZ"), numero("estoque", "Estoque atual", true),
                    numero("giro", "Giro (saída ÷ estoque)", false), numero("cobertura", "Cobertura (dias)", false));
            case GIRO_SAZONALIDADE -> List.of(produto, texto("mes", "Mês"), numero("quantidade", "Saídas", true));
            case GIRO_HORA -> List.of(produto, texto("hora", "Hora"), numero("quantidade", "Saídas", true));
            default -> throw new IllegalArgumentException(modelo.name());
        };
    }

    List<Map<String, Object>> linhas(Modelo modelo, Long empresaId, Long depositoId, LocalDate inicio, LocalDate fim) {
        List<Map<String, Object>> linhas = new ArrayList<>();
        switch (modelo) {
            case REPOSICAO_ABAIXO_MINIMO -> pontos.reposicao(empresaId, depositoId).forEach(r -> linhas.add(linha(
                    r.produtoId(), "deposito", r.depositoNome(), "disponivel", r.quantidadeDisponivel(), "minimo",
                    r.estoqueMinimo(), "ponto", r.pontoPedido(), "maximo", r.estoqueMaximo(), "sugerida",
                    r.quantidadeSugerida())));
            case REPOSICAO_SUGESTAO -> insights.reposicao(empresaId, DIAS_HISTORICO, PRAZO_DIAS, COBERTURA_DIAS)
                    .forEach(r -> linhas.add(linha(r.produtoId(), "disponivel", r.quantidadeDisponivel(), "consumoDiario",
                            r.consumoDiario(), "cobertura", r.diasCobertura(), "sugerida", r.quantidadeSugerida(),
                            "urgencia", r.urgencia())));
            case REPOSICAO_RUPTURA -> insights.ruptura(empresaId, DIAS_HISTORICO).forEach(r -> linhas.add(linha(
                    r.produtoId(), "dias", decimal(r.diasAteRuptura()), "dataRuptura", r.dataRuptura(), "confianca",
                    r.confianca(), "observados", decimal(r.diasObservados()), "comVenda",
                    decimal(r.diasComVenda()))));
            case GIRO_PARADOS -> insights.parados(empresaId, DIAS_HISTORICO).forEach(r -> linhas.add(linha(
                    r.produtoId(), "quantidade", r.quantidade(), "valor", r.valorImobilizado(), "ultimaSaida",
                    r.ultimaSaida() == null ? null : LocalDate.ofInstant(r.ultimaSaida(), ZONA), "acao",
                    String.valueOf(r.sugestao()), "motivo", r.motivo())));
            case GIRO_VENDIDOS -> vendidos(empresaId, inicio, fim, linhas);
            case GIRO_SAZONALIDADE, GIRO_HORA -> distribuicao(modelo, empresaId, inicio, fim, linhas);
            default -> throw new IllegalArgumentException(modelo.name());
        }
        return linhas;
    }

    /** Todo produto com saída no período ou saldo em estoque, do mais para o menos vendido. */
    private void vendidos(Long empresaId, LocalDate inicio, LocalDate fim, List<Map<String, Object>> linhas) {
        long dias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        int semanas = (int) (dias / 7);
        Map<Long, BigDecimal> total = new LinkedHashMap<>();
        Map<Long, BigDecimal[]> porSemana = new LinkedHashMap<>();
        for (Object[] c : consumo(empresaId, inicio, fim)) {
            Long produtoId = (Long) c[0];
            total.merge(produtoId, (BigDecimal) c[2], BigDecimal::add);
            int semana = (int) (ChronoUnit.DAYS.between(inicio, local(c[1]).toLocalDate()) / 7);
            if (semana < semanas) {
                BigDecimal[] serie = porSemana.computeIfAbsent(produtoId, k -> new BigDecimal[semanas]);
                serie[semana] = (serie[semana] == null ? BigDecimal.ZERO : serie[semana]).add((BigDecimal) c[2]);
            }
        }
        Map<Long, BigDecimal> estoque = new LinkedHashMap<>();
        Map<Long, BigDecimal> custo = new LinkedHashMap<>();
        for (Object[] s : repository.saldos(empresaId)) {
            Long produtoId = (Long) s[0];
            BigDecimal quantidade = (BigDecimal) s[2];
            estoque.put(produtoId, quantidade);
            if (quantidade.signum() > 0) {
                custo.put(produtoId, ((BigDecimal) s[3]).divide(quantidade, 6, RoundingMode.HALF_UP));
                total.putIfAbsent(produtoId, BigDecimal.ZERO);
            }
        }
        Map<Long, BigDecimal> valores = new LinkedHashMap<>();
        total.forEach((id, q) -> valores.put(id, q.max(BigDecimal.ZERO)
                .multiply(custo.getOrDefault(id, BigDecimal.ZERO)).setScale(2, RoundingMode.HALF_UP)));
        Map<Long, String> abc = abc(valores);
        total.entrySet().stream().sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed()).forEach(e -> {
            Long id = e.getKey();
            BigDecimal saida = e.getValue();
            BigDecimal saldo = estoque.getOrDefault(id, BigDecimal.ZERO);
            BigDecimal giro = saldo.signum() > 0 ? saida.divide(saldo, 2, RoundingMode.HALF_UP) : null;
            BigDecimal cobertura = saida.signum() > 0 ? saldo.max(BigDecimal.ZERO)
                    .multiply(BigDecimal.valueOf(dias)).divide(saida, 1, RoundingMode.DOWN) : null;
            linhas.add(linha(id, "quantidade", saida, "valor", valores.get(id), "abc", abc.get(id), "xyz",
                    xyz(porSemana.get(id)), "estoque", saldo, "giro", giro, "cobertura", cobertura));
        });
    }

    /** A até 80% do valor acumulado, B até 95%, C o restante (e tudo que não teve saída). */
    static Map<Long, String> abc(Map<Long, BigDecimal> valores) {
        BigDecimal total = valores.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, String> classes = new LinkedHashMap<>();
        BigDecimal anterior = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : valores.entrySet().stream()
                .sorted(Map.Entry.<Long, BigDecimal>comparingByValue(Comparator.reverseOrder())).toList()) {
            // pela fatia acumulada ANTES do item: o maior é sempre A, mesmo passando de 80% sozinho
            double fatia = total.signum() == 0 ? 1 : anterior.doubleValue() / total.doubleValue();
            classes.put(e.getKey(), e.getValue().signum() <= 0 ? "C" : fatia < 0.80 ? "A" : fatia < 0.95 ? "B" : "C");
            anterior = anterior.add(e.getValue());
        }
        return classes;
    }

    /** Variação da saída semanal: X estável (CV até 0,5), Y até 1, Z irregular; sem 4 semanas não classifica. */
    static String xyz(BigDecimal[] semanas) {
        if (semanas == null || semanas.length < 4) {
            return null;
        }
        double[] v = new double[semanas.length];
        double media = 0;
        for (int i = 0; i < v.length; i++) {
            v[i] = semanas[i] == null ? 0 : Math.max(0, semanas[i].doubleValue());
            media += v[i] / v.length;
        }
        if (media == 0) {
            return null;
        }
        double variancia = 0;
        for (double x : v) {
            variancia += (x - media) * (x - media) / v.length;
        }
        double cv = Math.sqrt(variancia) / media;
        return cv <= 0.5 ? "X" : cv <= 1 ? "Y" : "Z";
    }

    private void distribuicao(Modelo modelo, Long empresaId, LocalDate inicio, LocalDate fim,
            List<Map<String, Object>> linhas) {
        boolean porMes = modelo == Modelo.GIRO_SAZONALIDADE;
        Map<Long, Map<String, BigDecimal>> soma = new LinkedHashMap<>();
        for (Object[] c : consumo(empresaId, inicio, fim)) {
            ZonedDateTime quando = local(c[1]);
            String chave = porMes ? quando.toLocalDate().toString().substring(0, 7)
                    : "%02dh".formatted(quando.getHour());
            soma.computeIfAbsent((Long) c[0], k -> new TreeMap<>()).merge(chave, (BigDecimal) c[2], BigDecimal::add);
        }
        soma.forEach((id, porChave) -> porChave.forEach(
                (chave, q) -> linhas.add(linha(id, porMes ? "mes" : "hora", chave, "quantidade", q))));
    }

    /** Consumo líquido por produto e hora, só dentro do período. */
    private List<Object[]> consumo(Long empresaId, LocalDate inicio, LocalDate fim) {
        Instant limite = fim.plusDays(1).atStartOfDay(ZONA).toInstant();
        return repository.consumoPorHora(empresaId, inicio.atStartOfDay(ZONA).toInstant(),
                TipoMovimentoEstoque.SAIDA, TipoMovimentoEstoque.DEVOLUCAO, OrigemMovimentoEstoque.ESTORNO_COMPRA,
                List.of(OrigemMovimentoEstoque.ESTORNO_VENDA, OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE,
                        OrigemMovimentoEstoque.ESTORNO_ORDEM_SERVICO))
                .stream().filter(c -> ((Instant) c[1]).isBefore(limite)).toList();
    }

    private static ZonedDateTime local(Object instante) {
        return ((Instant) instante).atZone(ZONA);
    }

    private static BigDecimal decimal(Integer valor) {
        return valor == null ? null : BigDecimal.valueOf(valor);
    }

    private static Map<String, Object> linha(Long produtoId, Object... chaveValor) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("produtoId", produtoId);
        for (int i = 0; i < chaveValor.length; i += 2) {
            linha.put((String) chaveValor[i], chaveValor[i + 1]);
        }
        return linha;
    }
}
