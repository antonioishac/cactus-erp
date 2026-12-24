package br.com.cactusdigital.erp.common.report;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.common.report.ColunaRelatorio.Tipo;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Filtro;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Operador;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Ordem;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.Linha;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.TipoLinha;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.text.Collator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Aplica filtros, ordenação, agrupamento, escolha de colunas e subtotais sobre linhas que o serviço já
 * buscou (restritas às empresas do usuário). Coluna sigilosa sem permissão é tratada como inexistente:
 * não aparece, não filtra, não ordena e não agrupa (senão o custo vazaria por tentativa e erro).
 * <p>
 * Trabalha em memória: o serviço deve empurrar para o banco o que reduz volume (período, empresa).
 */
public final class MotorRelatorio {

    public static final int MAXIMO_GRUPOS = 3;

    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private MotorRelatorio() {
    }

    public static ResultadoRelatorio executar(List<ColunaRelatorio> definicao, List<?> registros,
            ConsultaRelatorio consulta, boolean podeVerCusto) {
        Map<String, ColunaRelatorio> visiveis = new LinkedHashMap<>();
        definicao.stream().filter(c -> podeVerCusto || !c.sigilosa()).forEach(c -> visiveis.put(c.chave(), c));
        if (consulta.agrupar().size() > MAXIMO_GRUPOS) {
            throw invalido("Agrupe por no máximo " + MAXIMO_GRUPOS + " campos.");
        }
        List<ColunaRelatorio> colunas = consulta.colunas().isEmpty() ? List.copyOf(visiveis.values())
                : consulta.colunas().stream().distinct().map(k -> coluna(visiveis, k)).toList();
        List<ColunaRelatorio> grupos = consulta.agrupar().stream().distinct().map(k -> coluna(visiveis, k)).toList();

        Predicate<Map<String, Object>> filtro = linha -> true;
        List<String> descricao = new ArrayList<>();
        for (Filtro f : consulta.filtros()) {
            ColunaRelatorio c = coluna(visiveis, f.campo());
            filtro = filtro.and(predicado(c, f));
            descricao.add(c.titulo() + " " + f.operador().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " "
                    + String.join(", ", f.valores()));
        }

        Comparator<Map<String, Object>> comparador = (a, b) -> 0;
        for (ColunaRelatorio g : grupos) {
            boolean decrescente = consulta.ordem().stream().anyMatch(o -> o.campo().equals(g.chave()) && o.decrescente());
            comparador = comparador.thenComparing(porColuna(g, decrescente));
        }
        for (Ordem o : consulta.ordem()) {
            comparador = comparador.thenComparing(porColuna(coluna(visiveis, o.campo()), o.decrescente()));
        }

        List<Map<String, Object>> filtradas = registros.stream().map(MotorRelatorio::paraMapa).filter(filtro)
                .sorted(comparador).toList();

        List<Linha> linhas = new ArrayList<>();
        montar(linhas, filtradas, grupos, 0, colunas);
        if (colunas.stream().anyMatch(ColunaRelatorio::somavel)) {
            linhas.add(new Linha(TipoLinha.TOTAL, 0, "Total geral", somar(filtradas, colunas)));
        }
        return new ResultadoRelatorio(colunas, linhas, filtradas.size(), String.join("; ", descricao));
    }

    private static void montar(List<Linha> saida, List<Map<String, Object>> linhas, List<ColunaRelatorio> grupos,
            int nivel, List<ColunaRelatorio> colunas) {
        if (nivel == grupos.size()) {
            for (Map<String, Object> linha : linhas) {
                Map<String, Object> valores = new LinkedHashMap<>();
                colunas.forEach(c -> valores.put(c.chave(), linha.get(c.chave())));
                saida.add(new Linha(TipoLinha.DETALHE, nivel, "", valores));
            }
            return;
        }
        ColunaRelatorio grupo = grupos.get(nivel);
        int inicio = 0;
        while (inicio < linhas.size()) {
            Object valor = linhas.get(inicio).get(grupo.chave());
            int fim = inicio + 1;
            while (fim < linhas.size() && Objects.equals(valor, linhas.get(fim).get(grupo.chave()))) {
                fim++;
            }
            List<Map<String, Object>> bloco = linhas.subList(inicio, fim);
            String texto = formatar(grupo, valor);
            saida.add(new Linha(TipoLinha.GRUPO, nivel, grupo.titulo() + ": " + texto, Map.of()));
            montar(saida, bloco, grupos, nivel + 1, colunas);
            if (colunas.stream().anyMatch(ColunaRelatorio::somavel)) {
                saida.add(new Linha(TipoLinha.SUBTOTAL, nivel, "Subtotal " + texto, somar(bloco, colunas)));
            }
            inicio = fim;
        }
    }

    private static Map<String, Object> somar(List<Map<String, Object>> linhas, List<ColunaRelatorio> colunas) {
        Map<String, Object> totais = new LinkedHashMap<>();
        for (ColunaRelatorio c : colunas) {
            if (c.somavel()) {
                totais.put(c.chave(), linhas.stream().map(l -> numero(l.get(c.chave()))).filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
        }
        return totais;
    }

    static String formatar(ColunaRelatorio coluna, Object valor) {
        if (valor == null) {
            return "(sem valor)";
        }
        return coluna.tipo() == Tipo.DATA ? data(valor).format(DATA_BR) : valor.toString();
    }

    static BigDecimal numero(Object valor) {
        if (valor == null) {
            return null;
        }
        return valor instanceof BigDecimal b ? b : new BigDecimal(valor.toString());
    }

    static LocalDate data(Object valor) {
        if (valor instanceof LocalDate d) {
            return d;
        }
        if (valor instanceof LocalDateTime d) {
            return d.toLocalDate();
        }
        if (valor instanceof Instant i) {
            return LocalDate.ofInstant(i, ZoneId.systemDefault());
        }
        return LocalDate.parse(valor.toString());
    }

    private static Object chave(ColunaRelatorio coluna, Object valor) {
        if (valor == null) {
            return null;
        }
        return switch (coluna.tipo()) {
            case NUMERO, MOEDA -> numero(valor);
            case DATA -> data(valor);
            case TEXTO -> valor.toString();
        };
    }

    private static int comparar(ColunaRelatorio coluna, Object a, Object b) {
        return switch (coluna.tipo()) {
            case NUMERO, MOEDA -> ((BigDecimal) a).compareTo((BigDecimal) b);
            case DATA -> ((LocalDate) a).compareTo((LocalDate) b);
            case TEXTO -> ((String) a).compareToIgnoreCase((String) b);
        };
    }

    private static Comparator<Map<String, Object>> porColuna(ColunaRelatorio coluna, boolean decrescente) {
        Collator collator = Collator.getInstance(Locale.of("pt", "BR"));
        Comparator<Object> natural = coluna.tipo() == Tipo.TEXTO ? collator::compare : (a, b) -> comparar(coluna, a, b);
        Comparator<Object> sentido = decrescente ? natural.reversed() : natural;
        Comparator<Map<String, Object>> porValor =
                Comparator.comparing(l -> chave(coluna, l.get(coluna.chave())), Comparator.nullsLast(sentido));
        // Desempate pelo valor exato, para que valores iguais fiquem contíguos no agrupamento.
        return porValor.thenComparing(l -> String.valueOf(l.get(coluna.chave())));
    }

    private static Predicate<Map<String, Object>> predicado(ColunaRelatorio coluna, Filtro filtro) {
        Operador op = filtro.operador();
        List<String> valores = filtro.valores();
        if (op == null || valores == null || valores.isEmpty() || (op == Operador.ENTRE && valores.size() != 2)) {
            throw invalido("Filtro incompleto em " + coluna.titulo() + ".");
        }
        if (op == Operador.CONTEM) {
            String trecho = valores.getFirst().toLowerCase(Locale.ROOT);
            return l -> l.get(coluna.chave()) != null
                    && l.get(coluna.chave()).toString().toLowerCase(Locale.ROOT).contains(trecho);
        }
        List<Object> alvos;
        try {
            alvos = valores.stream().map(v -> chave(coluna, v)).toList();
        } catch (NumberFormatException | DateTimeParseException e) {
            throw invalido("Valor inválido no filtro de " + coluna.titulo() + ".");
        }
        return l -> {
            Object v = chave(coluna, l.get(coluna.chave()));
            if (v == null) {
                return false;
            }
            return switch (op) {
                case IGUAL, EM -> alvos.stream().anyMatch(a -> comparar(coluna, v, a) == 0);
                case MAIOR_IGUAL -> comparar(coluna, v, alvos.getFirst()) >= 0;
                case MENOR_IGUAL -> comparar(coluna, v, alvos.getFirst()) <= 0;
                case ENTRE -> comparar(coluna, v, alvos.get(0)) >= 0 && comparar(coluna, v, alvos.get(1)) <= 0;
                case CONTEM -> false;
            };
        };
    }

    private static Map<String, Object> paraMapa(Object registro) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        if (registro instanceof Map<?, ?> linha) {
            linha.forEach((k, v) -> mapa.put(String.valueOf(k), v));
            return mapa;
        }
        for (RecordComponent componente : registro.getClass().getRecordComponents()) {
            try {
                mapa.put(componente.getName(), componente.getAccessor().invoke(registro));
            } catch (ReflectiveOperationException e) {
                throw new ReportGenerationException("Falha ao ler campo " + componente.getName(), e);
            }
        }
        return mapa;
    }

    private static ColunaRelatorio coluna(Map<String, ColunaRelatorio> visiveis, String chave) {
        ColunaRelatorio coluna = visiveis.get(chave);
        if (coluna == null) {
            throw invalido("Campo não disponível neste relatório: " + chave);
        }
        return coluna;
    }

    private static BusinessException invalido(String mensagem) {
        return new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, mensagem);
    }
}
