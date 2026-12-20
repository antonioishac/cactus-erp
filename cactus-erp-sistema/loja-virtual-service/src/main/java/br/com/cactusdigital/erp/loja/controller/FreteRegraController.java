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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Tabela de frete da loja")
@RestController
@RequestMapping("/api/v1/fretes-loja")
@RequiredArgsConstructor
public class FreteRegraController {

    private final FreteRegraService service;

    @Operation(summary = "Listar regras de frete")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<FreteRegraResponse> listar(@RequestParam Long lojaId) {
        return service.listar(lojaId);
    }

    @Operation(summary = "Criar regra de frete")
    @PostMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<FreteRegraResponse> criar(@Valid @RequestBody FreteRegraRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Atualizar regra de frete")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public FreteRegraResponse atualizar(@PathVariable Long id, @Valid @RequestBody FreteRegraRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Excluir regra de frete")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
