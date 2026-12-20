package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.*;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import br.com.cactusdigital.erp.loja.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Configuração da loja", description = "SEO, domínio, retirada e e-mails")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/configuracao")
@RequiredArgsConstructor
public class ConfiguracaoLojaController {

    private final ConfiguracaoLojaService service;

    @Operation(summary = "Configuração da loja (painel)")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public Configuracao consultar(@PathVariable Long lojaId) {
        return service.consultar(lojaId);
    }

    @Operation(summary = "Salvar a configuração; campo vazio limpa")
    @PutMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Configuracao salvar(@PathVariable Long lojaId, @Valid @RequestBody Configuracao request) {
        return service.salvar(lojaId, request);
    }
}
