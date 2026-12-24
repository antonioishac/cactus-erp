package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Recusa a ficha cujo produto seja alcançável a partir dos próprios insumos (direta ou indiretamente). */
@Component
@RequiredArgsConstructor
public class DetectorCiclo {

    private final FichaTecnicaRepository repository;

    public void validar(Long empresaId, Long produtoId, Collection<Long> insumos, Long fichaIgnorada) {
        Map<Long, Set<Long>> grafo = new HashMap<>();
        repository.arestas(empresaId, Situacao.ATIVO, fichaIgnorada)
                .forEach(a -> grafo.computeIfAbsent(a.getProdutoId(), k -> new HashSet<>()).add(a.getInsumoId()));
        var pendentes = new ArrayDeque<>(insumos);
        Set<Long> visitados = new HashSet<>();
        while (!pendentes.isEmpty()) {
            Long atual = pendentes.pop();
            if (atual.equals(produtoId)) {
                throw new BusinessException(ProducaoErrorCode.FICHA_CICLO);
            }
            if (visitados.add(atual)) {
                grafo.getOrDefault(atual, Set.of()).forEach(pendentes::push);
            }
        }
    }
}
