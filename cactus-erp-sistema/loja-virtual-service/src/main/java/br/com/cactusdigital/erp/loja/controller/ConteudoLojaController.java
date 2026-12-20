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

@Tag(name = "Páginas e menus da loja")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ConteudoLojaController {

    private final PaginaLojaService paginas;
    private final MenuLojaService menus;

    @Operation(summary = "Listar páginas institucionais")
    @GetMapping("/paginas-loja")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<PaginaResponse> listarPaginas(@RequestParam Long lojaId) {
        return paginas.listar(lojaId);
    }

    @Operation(summary = "Criar página")
    @PostMapping("/paginas-loja")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<PaginaResponse> criarPagina(@Valid @RequestBody PaginaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(paginas.criar(request));
    }

    @Operation(summary = "Atualizar página")
    @PutMapping("/paginas-loja/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PaginaResponse atualizarPagina(@PathVariable Long id, @Valid @RequestBody PaginaRequest request) {
        return paginas.atualizar(id, request);
    }

    @Operation(summary = "Excluir página")
    @DeleteMapping("/paginas-loja/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> excluirPagina(@PathVariable Long id) {
        paginas.excluir(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Listar itens de menu")
    @GetMapping("/menus-loja")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<MenuResponse> listarMenus(@RequestParam Long lojaId) {
        return menus.listar(lojaId);
    }

    @Operation(summary = "Criar item de menu (entra no fim da posição)")
    @PostMapping("/menus-loja")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<MenuResponse> criarMenu(@Valid @RequestBody MenuRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(menus.criar(request));
    }

    @Operation(summary = "Atualizar item de menu")
    @PutMapping("/menus-loja/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public MenuResponse atualizarMenu(@PathVariable Long id, @Valid @RequestBody MenuRequest request) {
        return menus.atualizar(id, request);
    }

    @Operation(summary = "Reordenar itens de uma posição do menu")
    @PutMapping("/menus-loja/ordem")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public List<MenuResponse> reordenarMenus(@RequestParam Long lojaId, @RequestParam PosicaoMenu posicao, @RequestBody br.com.cactusdigital.erp.loja.dto.OrdemRequest request) {
        return menus.reordenar(lojaId, posicao, request.ids());
    }

    @Operation(summary = "Excluir item de menu")
    @DeleteMapping("/menus-loja/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> excluirMenu(@PathVariable Long id) {
        menus.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
