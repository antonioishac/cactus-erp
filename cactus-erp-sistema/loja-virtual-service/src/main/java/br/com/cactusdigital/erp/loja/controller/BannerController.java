package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.BannerRequest;
import br.com.cactusdigital.erp.loja.dto.BannerResponse;
import br.com.cactusdigital.erp.loja.dto.OrdemRequest;
import br.com.cactusdigital.erp.loja.entity.PosicaoBanner;
import br.com.cactusdigital.erp.loja.service.BannerService;
import br.com.cactusdigital.erp.loja.service.ImagemProdutoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Banners da home", description = "Destaques da página inicial da vitrine, com agendamento e ordem")
@RestController
@RequestMapping("/api/v1/banners")
@RequiredArgsConstructor
public class BannerController {

    private final BannerService service;

    @Operation(summary = "Listar banners da loja")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<BannerResponse> listar(@RequestParam Long lojaId) {
        return service.listar(lojaId);
    }

    @Operation(summary = "Criar banner", description = "Entra no fim da fila da posição; a imagem é enviada à parte")
    @PostMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<BannerResponse> criar(@Valid @RequestBody BannerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Atualizar banner")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public BannerResponse atualizar(@PathVariable Long id, @Valid @RequestBody BannerRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Ativar ou inativar banner")
    @PatchMapping("/{id}/situacao")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public BannerResponse alterarSituacao(@PathVariable Long id, @RequestParam Situacao situacao) {
        return service.alterarSituacao(id, situacao);
    }

    @Operation(summary = "Reordenar banners de uma posição", description = "Ids na nova ordem; devem ser todos os da posição")
    @PutMapping("/ordem")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public List<BannerResponse> reordenar(@RequestParam Long lojaId, @RequestParam PosicaoBanner posicao,
            @Valid @RequestBody OrdemRequest request) {
        return service.reordenar(lojaId, posicao, request.ids());
    }

    @Operation(summary = "Enviar ou trocar a imagem do banner", description = "JPEG, PNG ou WebP, até 3 MB")
    @PutMapping(value = "/{id}/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public BannerResponse imagem(@PathVariable Long id, @RequestPart("arquivo") MultipartFile arquivo) {
        return service.definirImagem(id, arquivo);
    }

    @Operation(summary = "Imagem do banner (painel)")
    @GetMapping("/{id}/imagem")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public ResponseEntity<Resource> conteudo(@PathVariable Long id) {
        ImagemProdutoService.Conteudo c = service.imagem(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Excluir banner")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
