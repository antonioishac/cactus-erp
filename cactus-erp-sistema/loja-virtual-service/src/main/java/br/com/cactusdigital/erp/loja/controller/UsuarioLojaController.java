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

@Tag(name = "Equipe da loja")
@RestController
@RequestMapping("/api/v1/usuarios-loja")
@RequiredArgsConstructor
public class UsuarioLojaController {

    private final UsuarioLojaService service;

    @Operation(summary = "Papéis disponíveis")
    @GetMapping("/papeis")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<PapelResponse> papeis() {
        return java.util.Arrays.stream(br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja.values())
                .map(p -> new PapelResponse(p, p.descricao())).toList();
    }

    @Operation(summary = "Listar equipe")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<UsuarioResponse> listar(@RequestParam Long lojaId) {
        return service.listar(lojaId);
    }

    @Operation(summary = "Adicionar à equipe")
    @PostMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<UsuarioResponse> criar(@Valid @RequestBody UsuarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Alterar nome, papel ou situação")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public UsuarioResponse atualizar(@PathVariable Long id, @Valid @RequestBody UsuarioRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Remover da equipe")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
