package br.com.cactusdigital.erp.vendas.controller;

import br.com.cactusdigital.erp.vendas.dto.VendaPedidoLojaRequest;
import br.com.cactusdigital.erp.vendas.service.VendaPedidoLojaService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Só o loja-virtual-service tem VENDAS_PEDIDO_LOJA. */
@RestController
@RequestMapping("/api/v1/vendas/de-pedido-loja")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('VENDAS_PEDIDO_LOJA')")
public class VendaPedidoLojaController {

    private final VendaPedidoLojaService service;

    @Operation(summary = "Registrar o pedido pago da loja como venda confirmada (idempotente; sem estoque, título ou NF-e)")
    @PostMapping
    public Map<String, Long> registrar(@Valid @RequestBody VendaPedidoLojaRequest request) {
        return Map.of("vendaId", service.registrar(request));
    }

    @Operation(summary = "Refletir a devolução parcial na venda (idempotente; sem estoque, título ou documento fiscal)")
    @PostMapping("/{pedidoId}/ajustar-valor")
    public ResponseEntity<Void> ajustar(@PathVariable Long pedidoId,
            @Valid @RequestBody br.com.cactusdigital.erp.vendas.dto.AjusteVendaPedidoLojaRequest request) {
        service.ajustar(pedidoId, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Cancelar a venda de um pedido cancelado ou devolvido na loja")
    @PostMapping("/{pedidoId}/cancelar")
    public ResponseEntity<Void> cancelar(@PathVariable Long pedidoId) {
        service.cancelar(pedidoId);
        return ResponseEntity.noContent().build();
    }
}
