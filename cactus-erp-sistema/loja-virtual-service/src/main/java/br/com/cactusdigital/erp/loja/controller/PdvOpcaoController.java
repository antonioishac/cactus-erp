package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.service.PdvOpcaoService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Uso interno do sincronizacao-service: adicionais/meio a meio das lojas da filial, para o caixa. */
@RestController
@RequestMapping("/api/v1/pdv-opcoes")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('LOJA_PDV_OPERAR')")
public class PdvOpcaoController {

    private final PdvOpcaoService service;

    @GetMapping
    public List<PdvOpcaoService.OpcoesProduto> daFilial(@RequestParam Long empresaId) {
        return service.daFilial(empresaId);
    }
}
