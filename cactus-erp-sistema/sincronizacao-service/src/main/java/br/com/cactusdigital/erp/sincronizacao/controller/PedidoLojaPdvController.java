package br.com.cactusdigital.erp.sincronizacao.controller;

import br.com.cactusdigital.erp.sincronizacao.client.LojaClient;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Pedidos da loja/app da filial no PDV. {@code lojaId} = filial do caixa. */
@RestController
@RequestMapping("/api/v1/sync/pedidos-loja")
@RequiredArgsConstructor
public class PedidoLojaPdvController {

    private final LojaClient loja;
    private final LojaAutorizacaoService autorizacao;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String abertos(@RequestParam Long lojaId, @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        return loja.pedidosAbertos(lojaId);
    }

    /** Devolve a lista já atualizada. */
    @PostMapping(value = "/{id}/avancar", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String avancar(@PathVariable Long id, @RequestParam Long lojaId, @RequestParam String etapa,
            @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        loja.avancar(lojaId, id, etapa);
        return loja.pedidosAbertos(lojaId);
    }

    public record Cancelamento(String motivo) {}

    @PostMapping(value = "/{id}/cancelar", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    public String cancelar(@PathVariable Long id, @RequestParam Long lojaId, @RequestBody Cancelamento request,
            @AuthenticationPrincipal Jwt jwt) {
        exigirCaixa(jwt, lojaId);
        loja.cancelar(lojaId, id, request.motivo());
        return loja.pedidosAbertos(lojaId);
    }

    /** Traz dado do comprador: só token de caixa. Usuário do ERP usa a tela de pedidos, com as permissões da loja. */
    private void exigirCaixa(Jwt jwt, Long lojaId) {
        if (jwt.getClaim("lojaId") == null || jwt.getClaim("usuarioId") != null) {
            throw new AccessDeniedException("Só o caixa da filial");
        }
        autorizacao.validarAcesso(jwt, lojaId);
    }
}
