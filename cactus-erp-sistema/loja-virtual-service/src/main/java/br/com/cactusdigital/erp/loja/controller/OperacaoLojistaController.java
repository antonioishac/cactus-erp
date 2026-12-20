package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.*;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import br.com.cactusdigital.erp.loja.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Operação do lojista", description = "Clientes, carrinhos abandonados e estoque")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class OperacaoLojistaController {

    private final OperacaoLojistaService service;

    @Operation(summary = "Clientes da loja com pedidos e total gasto")
    @GetMapping("/lojas/{lojaId}/clientes")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<ClienteResumo> clientes(@PathVariable Long lojaId, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.clientes(lojaId, q, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))));
    }

    @Operation(summary = "Carrinhos abandonados")
    @GetMapping("/lojas/{lojaId}/carrinhos-abandonados")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<CarrinhoAbandonadoResumo> abandonados(@PathVariable Long lojaId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.carrinhosAbandonados(lojaId, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))));
    }

    @Operation(summary = "Estoque por variante, do menor disponível para o maior")
    @GetMapping("/lojas/{lojaId}/estoque")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<EstoqueLinha> estoque(@PathVariable Long lojaId, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean apenasBaixo, @RequestParam(defaultValue = "5") BigDecimal limite,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.estoque(lojaId, q, apenasBaixo, limite, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))));
    }

    @Operation(summary = "Ajuste rápido do saldo de estoque")
    @PatchMapping("/variantes-produto-loja/{id}/estoque")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public EstoqueLinha ajustar(@PathVariable Long id, @Valid @RequestBody AjusteEstoque request) {
        return service.ajustarEstoque(id, request);
    }
}
