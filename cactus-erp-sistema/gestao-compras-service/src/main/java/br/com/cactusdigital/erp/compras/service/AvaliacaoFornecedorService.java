package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.compras.dto.AvaliacaoFornecedorResponse;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraItemRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AvaliacaoFornecedorService {

    private final RecebimentoCompraItemRepository repository;

    @Transactional(readOnly = true)
    public List<AvaliacaoFornecedorResponse> avaliar(Long empresaId, LocalDate desde) {
        LocalDate hoje = LocalDate.now();
        Map<Long, LocalDate> ultimaEntrega = new HashMap<>();
        for (Object[] linha : repository.ultimasEntregas(empresaId, desde)) {
            ultimaEntrega.put((Long) linha[0], (LocalDate) linha[1]);
        }
        Map<Long, List<PedidoCompraItem>> porFornecedor = repository.itensPedidos(empresaId, desde).stream()
                .collect(Collectors.groupingBy(i -> i.getPedido().getFornecedorId(), LinkedHashMap::new, Collectors.toList()));

        List<AvaliacaoFornecedorResponse> resultado = new ArrayList<>();
        porFornecedor.forEach((fornecedorId, itens) -> {
            int pedidos = 0;
            int comPrazo = 0;
            int atrasados = 0;
            long diasAtraso = 0;
            BigDecimal pedido = BigDecimal.ZERO;
            BigDecimal recebido = BigDecimal.ZERO;
            for (var itensDoPedido : itens.stream().collect(Collectors.groupingBy(PedidoCompraItem::getPedido)).entrySet()) {
                var compra = itensDoPedido.getKey();
                LocalDate prevista = compra.getDataPrevistaEntrega();
                boolean completo = compra.getSituacao() == SituacaoPedidoCompra.RECEBIDO_TOTAL;
                if (!completo && (prevista == null || !prevista.isBefore(hoje))) {
                    continue;
                }
                pedidos++;
                for (PedidoCompraItem item : itensDoPedido.getValue()) {
                    pedido = pedido.add(item.getQuantidade());
                    recebido = recebido.add(item.getQuantidadeRecebida().min(item.getQuantidade()));
                }
                LocalDate entrega = completo ? ultimaEntrega.get(compra.getId()) : hoje;
                if (prevista != null && entrega != null) {
                    comPrazo++;
                    long atraso = ChronoUnit.DAYS.between(prevista, entrega);
                    if (atraso > 0) {
                        atrasados++;
                        diasAtraso += atraso;
                    }
                }
            }
            if (pedidos > 0) {
                resultado.add(new AvaliacaoFornecedorResponse(fornecedorId, pedidos, comPrazo, atrasados,
                        atrasados == 0 ? BigDecimal.ZERO : divide(BigDecimal.valueOf(diasAtraso), BigDecimal.valueOf(atrasados)),
                        divide(recebido.movePointRight(2), pedido)));
            }
        });
        resultado.sort(Comparator.comparing(AvaliacaoFornecedorResponse::percentualAtendido));
        return resultado;
    }

    private static BigDecimal divide(BigDecimal a, BigDecimal b) {
        return b.signum() == 0 ? BigDecimal.ZERO : a.divide(b, 1, RoundingMode.HALF_UP);
    }
}
