package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.service.ImagemProdutoService;
import br.com.cactusdigital.erp.loja.service.LogoLojaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Logo da loja")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/logo")
@RequiredArgsConstructor
public class LogoLojaController {

    private final LogoLojaService service;

    @Operation(summary = "Enviar ou trocar o logo", description = "JPEG, PNG ou WebP, até 1 MB")
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> definir(@PathVariable Long lojaId, @RequestPart("arquivo") MultipartFile arquivo) {
        service.definir(lojaId, arquivo);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Logo atual (painel)")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public ResponseEntity<Resource> conteudo(@PathVariable Long lojaId) {
        ImagemProdutoService.Conteudo c = service.conteudo(lojaId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Remover o logo")
    @DeleteMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> remover(@PathVariable Long lojaId) {
        service.remover(lojaId);
        return ResponseEntity.noContent().build();
    }
}
