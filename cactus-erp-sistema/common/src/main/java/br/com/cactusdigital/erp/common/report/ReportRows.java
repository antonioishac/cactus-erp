package br.com.cactusdigital.erp.common.report;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Monta linhas de relatório = campos do record + colunas extras calculadas (ex: nomes resolvidos
 * de outro serviço), sem alterar o DTO/JSON da API. O {@link ReportEngine} aceita essas linhas
 * ({@code Map}) no lugar dos records.
 */
public final class ReportRows {

    private ReportRows() {
    }

    /** Cada linha = componentes do record (mesmos nomes) + uma chave por entrada de {@code extras}. */
    public static <T extends Record> List<Map<String, Object>> comColunas(Collection<T> dados, Map<String, Function<T, Object>> extras) {
        List<Map<String, Object>> linhas = new ArrayList<>(dados.size());
        for (T registro : dados) {
            Map<String, Object> linha = new LinkedHashMap<>();
            for (RecordComponent componente : registro.getClass().getRecordComponents()) {
                try {
                    linha.put(componente.getName(), componente.getAccessor().invoke(registro));
                } catch (ReflectiveOperationException e) {
                    throw new ReportGenerationException("Falha ao ler campo '" + componente.getName() + "'", e);
                }
            }
            extras.forEach((nome, funcao) -> linha.put(nome, funcao.apply(registro)));
            linhas.add(linha);
        }
        return linhas;
    }
}
