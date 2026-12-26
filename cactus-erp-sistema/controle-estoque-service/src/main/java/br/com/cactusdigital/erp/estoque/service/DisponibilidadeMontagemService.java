package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Disponibilidade do produto montado na venda: a menor quantidade inteira que os insumos permitem montar. */
@Service
@RequiredArgsConstructor
public class DisponibilidadeMontagemService {

    private final MontagemVendaService montagem;
    private final SaldoEstoqueRepository repository;

    /** {@code atualizadoEm} é a mudança mais recente entre os insumos; nulo quando nenhum foi lançado. */
    public record Disponibilidade(BigDecimal quantidade, Instant atualizadoEm) {
    }

    @Transactional(readOnly = true)
    public Set<Long> compostos(Long empresaId) {
        return montagem.compostos(empresaId);
    }

    /** Só os produtos compostos entram no resultado. {@code depositoId} nulo = todos os depósitos da empresa. */
    @Transactional(readOnly = true)
    public Map<Long, Disponibilidade> calcular(Long empresaId, Long depositoId, Collection<Long> produtoIds) {
        Map<Long, Map<Long, BigDecimal>> composicoes = montagem.insumosPorUnidade(empresaId, produtoIds);
        if (composicoes.isEmpty()) {
            return Map.of();
        }
        Set<Long> insumos = composicoes.values().stream().flatMap(c -> c.keySet().stream()).collect(Collectors.toSet());
        Map<Long, Object[]> saldos = repository.disponiveis(empresaId, depositoId, insumos).stream()
                .collect(Collectors.toMap(l -> (Long) l[0], l -> l));
        Map<Long, Disponibilidade> resultado = new HashMap<>();
        composicoes.forEach((produtoId, porUnidade) -> {
            BigDecimal menor = null;
            Instant data = null;
            for (var insumo : porUnidade.entrySet()) {
                Object[] saldo = saldos.get(insumo.getKey());
                if (saldo != null && saldo[2] != null && (data == null || data.isBefore((Instant) saldo[2]))) {
                    data = (Instant) saldo[2];
                }
                if (insumo.getValue().signum() > 0) {
                    BigDecimal montavel = saldo == null ? BigDecimal.ZERO
                            : ((BigDecimal) saldo[1]).max(BigDecimal.ZERO).divide(insumo.getValue(), 0, RoundingMode.DOWN);
                    menor = menor == null ? montavel : menor.min(montavel);
                }
            }
            resultado.put(produtoId, new Disponibilidade(menor == null ? BigDecimal.ZERO : menor, data));
        });
        return resultado;
    }
}
