package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.compras.dto.PrazoEntregaResponse;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraItemRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prazo de entrega observado, pelos pedidos do último ano. */
@Service
@RequiredArgsConstructor
public class PrazoEntregaService {

    private final RecebimentoCompraItemRepository repository;

    @Transactional(readOnly = true)
    public List<PrazoEntregaResponse> porProduto(Long empresaId) {
        Map<Long, List<Long>> dias = new TreeMap<>();
        for (Object[] linha : repository.entregas(empresaId, LocalDate.now().minusYears(1))) {
            long prazo = ChronoUnit.DAYS.between((LocalDate) linha[1], (LocalDate) linha[2]);
            // recebimento datado antes do pedido é erro de digitação
            if (prazo >= 0) {
                dias.computeIfAbsent((Long) linha[0], k -> new ArrayList<>()).add(prazo);
            }
        }
        return dias.entrySet().stream()
                .map(e -> new PrazoEntregaResponse(e.getKey(),
                        (int) Math.ceil(e.getValue().stream().mapToLong(Long::longValue).average().orElse(0)),
                        e.getValue().size()))
                .toList();
    }
}
