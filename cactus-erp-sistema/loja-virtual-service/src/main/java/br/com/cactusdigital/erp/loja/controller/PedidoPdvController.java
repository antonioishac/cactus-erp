package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.CancelarPedidoRequest;
import br.com.cactusdigital.erp.loja.dto.PedidoPdvResponse;
import br.com.cactusdigital.erp.loja.service.PedidoPdvService;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Uso interno do sincronizacao-service, que valida a filial do token de caixa antes de chamar. */
@RestController
@RequestMapping("/api/v1/pdv-pedidos")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('LOJA_PDV_OPERAR')")
public class PedidoPdvController {

    private final PedidoPdvService service;

    @GetMapping
    public List<PedidoPdvResponse> abertos(@RequestParam Long empresaId) {
        return service.abertos(empresaId);
    }

    @PostMapping("/{id}/avancar")
    public void avancar(@PathVariable Long id, @RequestParam Long empresaId, @RequestParam String etapa) {
        service.avancar(empresaId, id, etapa);
    }

    /** A autorização do gerente é feita no caixa, que grava o nome dele no motivo. */
    @PostMapping("/{id}/cancelar")
    public void cancelar(@PathVariable Long id, @RequestParam Long empresaId,
            @Valid @RequestBody CancelarPedidoRequest request) {
        service.cancelar(empresaId, id, request);
    }
}
