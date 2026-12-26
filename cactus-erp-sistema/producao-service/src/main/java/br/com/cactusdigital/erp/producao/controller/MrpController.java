package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.producao.dto.MrpResponse;
import br.com.cactusdigital.erp.producao.service.MrpService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "MRP", description = "Sugestão de ordens de produção e requisições de compra; não grava nada")
@RestController
@RequestMapping("/api/v1/mrp")
@RequiredArgsConstructor
public class MrpController {

    private final MrpService service;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public MrpResponse calcular(@RequestParam Long empresaId) {
        return service.calcular(empresaId);
    }
}
