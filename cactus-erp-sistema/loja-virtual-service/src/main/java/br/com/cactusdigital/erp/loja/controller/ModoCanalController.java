package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.SituacaoErpResponse;
import br.com.cactusdigital.erp.loja.dto.VinculoDepositoRequest;
import br.com.cactusdigital.erp.loja.dto.VinculoProdutoRequest;
import br.com.cactusdigital.erp.loja.service.ModoCanalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Modo canal (ERP)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ModoCanalController {

    private final ModoCanalService service;

    @Operation(summary = "Definir o depósito do ERP da loja (plataforma); nulo desliga o modo canal")
    @PutMapping("/lojas/{lojaId}/erp")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> vincularDeposito(@PathVariable Long lojaId, @RequestBody VinculoDepositoRequest request) {
        service.vincularDeposito(lojaId, request.depositoErpId());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Definir o cliente do ERP que recebe os títulos (plataforma); nulo não gera título")
    @PutMapping("/lojas/{lojaId}/erp/cliente")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> vincularCliente(
            @PathVariable Long lojaId, @RequestBody br.com.cactusdigital.erp.loja.dto.VinculoClienteRequest request) {
        service.vincularCliente(lojaId, request.clienteErpId());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Cadastros de vendas do ERP para o pedido pago virar venda (plataforma)")
    @PutMapping("/lojas/{lojaId}/erp/venda")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> vincularVenda(
            @PathVariable Long lojaId, @RequestBody br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest request) {
        service.vincularVenda(lojaId, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Vincular a variante a um produto do ERP (plataforma)")
    @PutMapping("/variantes/{varianteId}/erp")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> vincularProduto(@PathVariable Long varianteId, @RequestBody VinculoProdutoRequest request) {
        service.vincularProduto(varianteId, request.produtoErpId());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Vincular de uma vez as variantes soltas, pelo GTIN ou SKU (plataforma)")
    @PostMapping("/lojas/{lojaId}/erp/vincular-em-lote")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public br.com.cactusdigital.erp.loja.dto.VinculoEmLoteResponse vincularEmLote(@PathVariable Long lojaId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean previa) {
        return service.vincularEmLote(lojaId, previa);
    }

    @Operation(summary = "Criar produtos da loja a partir do ERP, inativos e já vinculados (plataforma)")
    @PostMapping("/lojas/{lojaId}/erp/importar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public br.com.cactusdigital.erp.loja.dto.ImportarProdutosResponse importar(
            @PathVariable Long lojaId,
            @jakarta.validation.Valid @RequestBody br.com.cactusdigital.erp.loja.dto.ImportarProdutosRequest request) {
        return service.importar(lojaId, request);
    }

    @Operation(summary = "Situação da integração: vínculos e lançamentos ainda não aceitos pelo ERP")
    @GetMapping("/lojas/{lojaId}/erp")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public SituacaoErpResponse situacao(@PathVariable Long lojaId) {
        return service.situacao(lojaId);
    }

    @Operation(summary = "Enviar pendências e trazer preço/estoque agora")
    @PostMapping("/lojas/{lojaId}/erp/sincronizar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public SituacaoErpResponse sincronizar(@PathVariable Long lojaId) {
        return service.sincronizar(lojaId);
    }
}
