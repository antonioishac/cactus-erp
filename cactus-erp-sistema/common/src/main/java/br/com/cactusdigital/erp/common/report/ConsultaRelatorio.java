package br.com.cactusdigital.erp.common.report;

import java.util.List;

/** O que o usuário pediu: colunas, até 3 níveis de agrupamento, ordenação e filtros (combinados com E). */
public record ConsultaRelatorio(List<String> colunas, List<String> agrupar, List<Ordem> ordem, List<Filtro> filtros) {

    public enum Operador { IGUAL, EM, CONTEM, MAIOR_IGUAL, MENOR_IGUAL, ENTRE }

    public record Ordem(String campo, boolean decrescente) {
    }

    /** Valores como texto: número com ponto decimal, data em ISO (aaaa-mm-dd). */
    public record Filtro(String campo, Operador operador, List<String> valores) {
    }

    public ConsultaRelatorio {
        colunas = colunas == null ? List.of() : List.copyOf(colunas);
        agrupar = agrupar == null ? List.of() : List.copyOf(agrupar);
        ordem = ordem == null ? List.of() : List.copyOf(ordem);
        filtros = filtros == null ? List.of() : List.copyOf(filtros);
    }
}
