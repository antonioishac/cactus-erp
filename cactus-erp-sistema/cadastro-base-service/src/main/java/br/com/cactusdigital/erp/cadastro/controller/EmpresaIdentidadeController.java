package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.EmpresaIdentidadeResponse;
import br.com.cactusdigital.erp.cadastro.service.EmpresaIdentidadeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Identidade da empresa", description = "Logo e dados de cabeçalho dos relatórios")
@RestController
@RequestMapping("/api/v1/empresas")
@RequiredArgsConstructor
public class EmpresaIdentidadeController {

    private final EmpresaIdentidadeService service;

    @Operation(summary = "Identidade da empresa ativa da sessão (cabeçalho de relatório)",
            description = "Qualquer usuário autenticado lê só a PRÓPRIA empresa — são os mesmos dados impressos em todo relatório.")
    @GetMapping("/identidade")
    @PreAuthorize("isAuthenticated()")
    public EmpresaIdentidadeResponse identidade(@AuthenticationPrincipal Jwt jwt) {
        Number empresaId = jwt.getClaim("empresaId");
        return service.identidade(empresaId.longValue());
    }

    @Operation(summary = "Enviar o logo da empresa (PNG ou JPEG, até 1 MB)")
    @PutMapping(value = "/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CADASTRO_EMPRESA_EDITAR')")
    public ResponseEntity<Void> enviarLogo(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        service.salvarLogo(id, arquivo.getBytes());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Remover o logo (os relatórios voltam a usar a marca Cactus)")
    @DeleteMapping("/{id}/logo")
    @PreAuthorize("hasAuthority('CADASTRO_EMPRESA_EDITAR')")
    public ResponseEntity<Void> removerLogo(@PathVariable Long id) {
        service.removerLogo(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Baixar o logo da empresa")
    @GetMapping("/{id}/logo")
    @PreAuthorize("hasAuthority('CADASTRO_EMPRESA_CONSULTAR')")
    public ResponseEntity<byte[]> logo(@PathVariable Long id) {
        return service.logo(id)
                .map(l -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(l.getContentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(l.getConteudo()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
