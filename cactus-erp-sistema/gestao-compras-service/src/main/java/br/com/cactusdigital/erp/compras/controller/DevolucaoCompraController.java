package br.com.cactusdigital.erp.compras.controller;

import br.com.cactusdigital.erp.compras.dto.DevolucaoCompraRequest;
import br.com.cactusdigital.erp.compras.dto.DevolucaoCompraResponse;
import br.com.cactusdigital.erp.compras.service.DevolucaoCompraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Devolução a Fornecedor", description = "Sem NF-e: baixa o estoque e abate o contas a pagar")
@RestController
@RequestMapping("/api/v1/pedidos/{pedidoId}/devolucoes")
@RequiredArgsConstructor
public class DevolucaoCompraController {

    private final DevolucaoCompraService service;
    private final br.com.cactusdigital.erp.compras.service.EstornoDevolucaoCompraService estornoService;

    @Operation(summary = "Devoluções do pedido")
    @GetMapping
    @PreAuthorize("hasAuthority('COMPRAS_CONSULTAR')")
    public List<DevolucaoCompraResponse> listar(@PathVariable Long pedidoId) {
        return service.listar(pedidoId);
    }

    @Operation(summary = "Registrar devolução", description = "Idempotente pela chave enviada")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public DevolucaoCompraResponse registrar(@PathVariable Long pedidoId, @Valid @RequestBody DevolucaoCompraRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.registrar(pedidoId, request, jwt.getClaim("usuarioId"));
    }

    @Operation(summary = "Estornar devolução lançada errado",
            description = "Volta o estoque, estorna o abatimento e o lançamento contábil; pode ser repetido após falha")
    @PostMapping("/{devolucaoId}/estornar")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public DevolucaoCompraResponse estornar(@PathVariable Long pedidoId, @PathVariable Long devolucaoId,
            @Valid @RequestBody br.com.cactusdigital.erp.compras.dto.EstornarDevolucaoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return estornoService.estornar(pedidoId, devolucaoId, request.motivo(), jwt.getClaim("usuarioId"));
    }
}
