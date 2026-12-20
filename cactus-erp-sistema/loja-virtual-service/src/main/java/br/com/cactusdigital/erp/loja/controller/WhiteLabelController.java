package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.BlocoConfiancaRequest;
import br.com.cactusdigital.erp.loja.dto.TemaRequest;
import br.com.cactusdigital.erp.loja.dto.TemaResponse;
import br.com.cactusdigital.erp.loja.entity.TipoMarca;
import br.com.cactusdigital.erp.loja.service.ImagemProdutoService;
import br.com.cactusdigital.erp.loja.service.MarcaLojaService;
import br.com.cactusdigital.erp.loja.service.BlocoConfiancaService;
import br.com.cactusdigital.erp.loja.service.TemaLojaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Painel do lojista: tema, imagens de marca e blocos de confiança. */
@Tag(name = "White label (painel)")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}")
@RequiredArgsConstructor
public class WhiteLabelController {

    private final TemaLojaService tema;
    private final MarcaLojaService marca;
    private final BlocoConfiancaService blocos;

    @Operation(summary = "Tema atual (mesma estrutura da vitrine, para pré-visualizar)")
    @GetMapping("/tema")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public TemaResponse tema(@PathVariable Long lojaId) {
        return tema.buscar(lojaId);
    }

    @Operation(summary = "Salvar o tema completo", description = "Substitui tudo; campo nulo volta ao padrão. Fonte só da lista permitida; "
            + "CSS é validado (sem @import, expression, javascript:, url() fora de https); domínio próprio é único entre as lojas.")
    @PutMapping("/tema")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public TemaResponse salvarTema(@PathVariable Long lojaId, @Valid @RequestBody TemaRequest request) {
        return tema.salvar(lojaId, request);
    }

    @Operation(summary = "Enviar imagem de marca", description = "tipo = logo-escuro (1 MB) | favicon (256 KB) | imagem-social (2 MB); JPEG, PNG ou WebP. "
            + "O logo claro segue em PUT /lojas/{id}/logo.")
    @PutMapping(value = "/marca/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> definirMarca(@PathVariable Long lojaId, @PathVariable String tipo,
            @RequestPart("arquivo") MultipartFile arquivo) {
        marca.definir(lojaId, TipoMarca.doSlug(tipo), arquivo);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Imagem de marca atual (painel)")
    @GetMapping("/marca/{tipo}")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public ResponseEntity<Resource> marca(@PathVariable Long lojaId, @PathVariable String tipo) {
        ImagemProdutoService.Conteudo c = marca.conteudo(lojaId, TipoMarca.doSlug(tipo));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Remover imagem de marca")
    @DeleteMapping("/marca/{tipo}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> removerMarca(@PathVariable Long lojaId, @PathVariable String tipo) {
        marca.remover(lojaId, TipoMarca.doSlug(tipo));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Blocos de confiança")
    @GetMapping("/blocos-confianca")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<BlocoConfiancaRequest> listarBlocos(@PathVariable Long lojaId) {
        return blocos.listar(lojaId);
    }

    @Operation(summary = "Substituir os blocos de confiança", description = "Máx. 8, na ordem enviada")
    @PutMapping("/blocos-confianca")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Void> salvarBlocos(@PathVariable Long lojaId, @Valid @RequestBody List<@Valid BlocoConfiancaRequest> blocos) {
        this.blocos.substituir(lojaId, blocos);
        return ResponseEntity.noContent().build();
    }
}
