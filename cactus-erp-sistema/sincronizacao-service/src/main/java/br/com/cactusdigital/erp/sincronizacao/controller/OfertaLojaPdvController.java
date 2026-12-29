package br.com.cactusdigital.erp.sincronizacao.controller;

import br.com.cactusdigital.erp.sincronizacao.client.LojaClient;
import br.com.cactusdigital.erp.sincronizacao.service.LojaAutorizacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Adicionais/meio a meio do delivery para o PDV da filial ({@code lojaId} = filial do caixa). */
@RestController
@RequestMapping("/api/v1/sync/ofertas-loja")
@RequiredArgsConstructor
public class OfertaLojaPdvController {

    private final LojaClient loja;
    private final LojaAutorizacaoService autorizacao;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String daFilial(@RequestParam Long lojaId, @AuthenticationPrincipal Jwt jwt) {
        autorizacao.validarAcesso(jwt, lojaId);
        return loja.ofertas(lojaId);
    }
}
