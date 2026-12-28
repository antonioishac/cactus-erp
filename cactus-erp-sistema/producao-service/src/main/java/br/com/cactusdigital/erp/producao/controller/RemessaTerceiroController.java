package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.producao.dto.RemessaTerceiroDto;
import br.com.cactusdigital.erp.producao.service.RemessaTerceiroService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Industrialização por terceiros", description = "Controle de remessas e retornos (sem NF-e)")
@RestController
@RequestMapping("/api/v1/remessas-terceiros")
@RequiredArgsConstructor
public class RemessaTerceiroController {

    private final RemessaTerceiroService service;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PagedModel<RemessaTerceiroDto> listar(@RequestParam Long empresaId,
            @RequestParam(required = false) Boolean pendente, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pagina = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "dataRemessa", "id"));
        return new PagedModel<>(service.listar(empresaId, pendente, pagina));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<RemessaTerceiroDto> criar(@Valid @RequestBody RemessaTerceiroDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(dto));
    }

    @PostMapping("/{id}/retornos")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public RemessaTerceiroDto retornar(@PathVariable Long id, @RequestParam Long empresaId,
            @Valid @RequestBody RemessaTerceiroDto.Retorno retorno) {
        return service.retornar(id, empresaId, retorno);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id, @RequestParam Long empresaId) {
        service.excluir(id, empresaId);
        return ResponseEntity.noContent().build();
    }
}
