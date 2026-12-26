package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.producao.dto.AlertaMargemResponse;
import br.com.cactusdigital.erp.producao.service.AlertaMargemService;
import br.com.cactusdigital.erp.producao.dto.PerfilPrecoRequest;
import br.com.cactusdigital.erp.producao.dto.PerfilPrecoResponse;
import br.com.cactusdigital.erp.producao.dto.PrecoResponse;
import br.com.cactusdigital.erp.producao.service.PerfilPrecoService;
import br.com.cactusdigital.erp.producao.service.PrecoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Formação de preço", description = "Perfis de preço (markup divisor) e preço sugerido por ficha")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PrecoController {

    private final PerfilPrecoService perfilService;
    private final PrecoService precoService;
    private final AlertaMargemService alertaService;

    @GetMapping("/perfis-preco")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PageResponse<PerfilPrecoResponse> listar(@RequestParam Long empresaId,
            @PageableDefault(sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(perfilService.listar(empresaId, pageable));
    }

    @PostMapping("/perfis-preco")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<PerfilPrecoResponse> criar(@Valid @RequestBody PerfilPrecoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(perfilService.criar(request));
    }

    @PutMapping("/perfis-preco/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public PerfilPrecoResponse atualizar(@PathVariable Long id, @Valid @RequestBody PerfilPrecoRequest request) {
        return perfilService.atualizar(id, request);
    }

    @DeleteMapping("/perfis-preco/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        perfilService.excluir(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/precos/alertas")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR') and hasAuthority('CUSTO_CONSULTAR')")
    public AlertaMargemResponse alertas(@RequestParam Long perfilId) {
        return alertaService.verificar(perfilId);
    }

    @GetMapping("/fichas/{id}/preco")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PrecoResponse preco(@PathVariable Long id, @RequestParam Long perfilId) {
        return precoService.calcular(id, perfilId);
    }
}
