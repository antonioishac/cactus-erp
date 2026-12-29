package br.com.cactusdigital.erp.sincronizacao.controller;

import br.com.cactusdigital.erp.sincronizacao.client.VendasClient;
import br.com.cactusdigital.erp.sincronizacao.service.LojaAutorizacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Orçamentos aprovados e vendedores do ERP no caixa. {@code lojaId} = filial do caixa. */
@RestController
@RequestMapping("/api/v1/sync")
@RequiredArgsConstructor
public class VendasPdvController {

    private final VendasClient vendas;
    private final LojaAutorizacaoService autorizacao;

    @GetMapping(value = "/orcamentos", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String orcamentos(@RequestParam Long lojaId, @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        return vendas.orcamentos(lojaId);
    }

    @PostMapping(value = "/orcamentos/{id}/reservar", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String reservar(@PathVariable Long id, @RequestParam Long lojaId, @RequestParam String referencia,
            @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        return vendas.reservar(lojaId, id, referencia);
    }

    @PostMapping("/orcamentos/{id}/liberar")
    @PreAuthorize("isAuthenticated()")
    public void liberar(@PathVariable Long id, @RequestParam Long lojaId, @RequestParam String referencia,
            @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        vendas.liberar(lojaId, id, referencia);
    }

    @GetMapping(value = "/vendedores", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String vendedores(@RequestParam Long lojaId, @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        return vendas.vendedores();
    }

    /** Só o caixa da própria filial (token de loja); usuário do ERP usa as telas de vendas. */
    private void exigirCaixa(Jwt jwt, Long lojaId) {
        if (jwt.getClaim("lojaId") == null) {
            throw new AccessDeniedException("Disponível só para o caixa da loja.");
        }
        autorizacao.validarAcesso(jwt, lojaId);
    }
}
