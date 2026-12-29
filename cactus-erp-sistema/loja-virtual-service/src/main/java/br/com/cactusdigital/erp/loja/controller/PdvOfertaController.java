package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.service.PdvOfertaService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Uso interno do sincronizacao-service: combos e leve X pague Y das lojas da filial, para o caixa. */
@RestController
@RequestMapping("/api/v1/pdv-ofertas")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('LOJA_PDV_OPERAR')")
public class PdvOfertaController {

    private final PdvOfertaService service;

    @GetMapping
    public List<PdvOfertaService.OfertaPdv> daFilial(@RequestParam Long empresaId) {
        return service.daFilial(empresaId);
    }
}
