package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.producao.dto.BlocoKPreviaResponse;
import br.com.cactusdigital.erp.producao.service.BlocoKService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Bloco K", description = "Prévia de produção e consumo para conferência; não gera o arquivo do SPED")
@RestController
@RequestMapping("/api/v1/bloco-k")
@RequiredArgsConstructor
public class BlocoKController {

    private final BlocoKService service;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public BlocoKPreviaResponse previa(@RequestParam Long empresaId, @RequestParam LocalDate de,
            @RequestParam LocalDate ate) {
        return service.previa(empresaId, de, ate);
    }
}
