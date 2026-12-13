package br.com.cactusdigital.erp.common.report;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Resolve nomes de ids de outro serviço pra relatórios exportados, com garantias de robustez:
 * ids nulos/duplicados são descartados, a chamada é feita em lotes de {@link #TAMANHO_LOTE} (uma
 * chamada por lote, nunca por id) e QUALQUER falha vira mapa vazio — relatório nunca quebra por
 * não conseguir resolver nome; o fallback é {@code "#id"} via {@link #nomeOuId}.
 */
public final class NomeResolver {

    public static final int TAMANHO_LOTE = 500;

    private static final Logger log = LoggerFactory.getLogger(NomeResolver.class);

    private NomeResolver() {
    }

    public static Map<Long, String> resolver(NomeLookup lookup, Collection<Long> ids) {
        List<Long> unicos = new ArrayList<>(new LinkedHashSet<>(ids.stream().filter(Objects::nonNull).toList()));
        Map<Long, String> resultado = new HashMap<>();
        for (int inicio = 0; inicio < unicos.size(); inicio += TAMANHO_LOTE) {
            List<Long> lote = unicos.subList(inicio, Math.min(inicio + TAMANHO_LOTE, unicos.size()));
            try {
                Map<Long, String> parcial = lookup.resolver(lote);
                if (parcial != null) {
                    resultado.putAll(parcial);
                }
            } catch (RuntimeException e) {
                log.warn("Falha ao resolver nomes em lote ({} ids) — relatório segue com '#id': {}", lote.size(), e.getMessage());
            }
        }
        return resultado;
    }

    /** Nome resolvido, ou {@code "#id"} se ausente; {@code null} se o próprio id for nulo. */
    public static String nomeOuId(Map<Long, String> nomes, Long id) {
        if (id == null) {
            return null;
        }
        String nome = nomes.get(id);
        return nome != null && !nome.isBlank() ? nome : "#" + id;
    }

    /** Nome de um único id (filtros de cabeçalho dos relatórios); "#id" se não resolver, {@code null} se o id for nulo. */
    public static String nomeUnico(NomeLookup lookup, Long id) {
        if (id == null) {
            return null;
        }
        return nomeOuId(resolver(lookup, List.of(id)), id);
    }
}
