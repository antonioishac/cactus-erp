package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.service.ImagemProdutoArquivoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Upload e entrega das fotos de produto. A URL devolvida pelo upload é a que vai em {@code ProdutoImagemDTO.url}. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Imagens de produto")
public class ImagemProdutoController {

    private final ImagemProdutoArquivoService servico;

    @PostMapping(value = "/produtos/imagens/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('CADASTRO_PRODUTO_CRIAR', 'CADASTRO_PRODUTO_EDITAR')")
    @Operation(summary = "Envia a foto de um produto e devolve a URL pública para usar na imagem do produto")
    public Map<String, String> enviar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return Map.of("url", servico.armazenar(arquivo.getBytes()));
    }

    @GetMapping("/imagens-produto/{chave}")
    @Operation(summary = "Foto de produto (pública, sem token: o PDV e a loja carregam por URL)")
    public ResponseEntity<Resource> baixar(@PathVariable String chave) {
        return servico.ler(chave)
                .map(recurso -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(ImagemProdutoArquivoService.contentTypeDaChave(chave)))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic().immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(recurso))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
