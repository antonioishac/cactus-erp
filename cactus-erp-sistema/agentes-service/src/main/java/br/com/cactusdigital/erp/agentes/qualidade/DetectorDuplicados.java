package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.Achado.Pendencia;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Duplicados prováveis: mesmo GTIN válido ou descrição equivalente depois de normalizada. Só SINALIZA (sem valor
 * sugerido e sem campo): quem decide o que fazer com os produtos é uma pessoa — o agente nunca mescla nem inativa.
 */
public final class DetectorDuplicados {

    private static final int TAMANHO_MINIMO_CHAVE = 5;

    private DetectorDuplicados() {
    }

    public static List<Achado> detectar(List<ProdutoQualidade> produtos, int maxRelacionados) {
        Map<String, List<ProdutoQualidade>> grupos = new LinkedHashMap<>();
        for (ProdutoQualidade p : produtos) {
            if (p.gtin() != null && GtinValidador.valido(p.gtin())) {
                grupos.computeIfAbsent("G:" + p.gtin(), k -> new ArrayList<>()).add(p);
            }
            String chave = NormalizadorDescricao.chave(p.nome());
            if (chave.length() >= TAMANHO_MINIMO_CHAVE) {
                grupos.computeIfAbsent("N:" + chave, k -> new ArrayList<>()).add(p);
            }
        }
        Map<Long, Set<Long>> parecidos = new LinkedHashMap<>();
        Map<Long, Set<String>> motivos = new HashMap<>();
        Map<Long, ProdutoQualidade> porId = new HashMap<>();
        grupos.forEach((chave, membros) -> {
            if (membros.size() < 2) {
                return;
            }
            String motivo = chave.startsWith("G:") ? "o mesmo GTIN " + chave.substring(2) : "a descrição equivalente";
            for (ProdutoQualidade p : membros) {
                porId.put(p.id(), p);
                motivos.computeIfAbsent(p.id(), k -> new LinkedHashSet<>()).add(motivo);
                Set<Long> outros = parecidos.computeIfAbsent(p.id(), k -> new TreeSet<>());
                membros.stream().map(ProdutoQualidade::id).filter(id -> !id.equals(p.id())).forEach(outros::add);
            }
        });
        List<Achado> achados = new ArrayList<>();
        parecidos.forEach((id, outros) -> {
            ProdutoQualidade p = porId.get(id);
            List<Long> lista = outros.stream().limit(maxRelacionados).toList();
            String ids = String.join(",", lista.stream().map(String::valueOf).toList());
            String justificativa = "Possível duplicado: tem " + String.join(" e ", motivos.get(id)) + " dos produtos " + ids
                    + (outros.size() > lista.size() ? " e outros " + (outros.size() - lista.size()) : "")
                    + ". Nada é mesclado automaticamente: revise e decida.";
            achados.add(new Achado(p.id(), p.nome(), ProblemaQualidade.DUPLICADO_PROVAVEL, null, null, null, null, Origem.REGRA, ids,
                    justificativa, Pendencia.NENHUMA));
        });
        return achados;
    }
}
