package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.ImagemProdutoResponse;
import br.com.cactusdigital.erp.loja.service.ImagemProdutoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Imagens do produto")
@RestController
@RequestMapping("/api/v1/produtos-loja/{produtoId}/imagens")
@RequiredArgsConstructor
public class ImagemProdutoController {

    private final ImagemProdutoService service;

    @Operation(summary = "Imagens do produto, a principal primeiro")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<ImagemProdutoResponse> listar(@PathVariable Long produtoId) {
        return service.listar(produtoId);
    }

    @Operation(summary = "Enviar imagem", description = "JPEG, PNG ou WebP, até 5 MB, no máximo 8 por produto")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<ImagemProdutoResponse> adicionar(
            @PathVariable Long produtoId, @RequestPart("arquivo") MultipartFile arquivo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.adicionar(produtoId, arquivo));
    }

    @Operation(summary = "Conteúdo da imagem (painel)")
    @GetMapping("/{imagemId}/conteudo")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public ResponseEntity<Resource> conteudo(@PathVariable Long produtoId, @PathVariable Long imagemId) {
        ImagemProdutoService.Conteudo c = service.conteudo(produtoId, imagemId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Reordenar imagens", description = "Ids na nova ordem; a primeira vira a principal")
    @PutMapping("/ordem")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> reordenar(@PathVariable Long produtoId,
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody br.com.cactusdigital.erp.loja.dto.OrdemRequest request) {
        service.reordenar(produtoId, request.ids());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Tornar a imagem principal")
    @PutMapping("/{imagemId}/principal")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> tornarPrincipal(@PathVariable Long produtoId, @PathVariable Long imagemId) {
        service.tornarPrincipal(produtoId, imagemId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Excluir imagem")
    @DeleteMapping("/{imagemId}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> remover(@PathVariable Long produtoId, @PathVariable Long imagemId) {
        service.remover(produtoId, imagemId);
        return ResponseEntity.noContent().build();
    }
}
