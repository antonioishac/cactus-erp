package br.com.cactusdigital.erp.vendas.controller;

import br.com.cactusdigital.erp.vendas.dto.PdvOrcamentoResponse;
import br.com.cactusdigital.erp.vendas.dto.PdvVendedorResponse;
import br.com.cactusdigital.erp.vendas.service.PdvOrcamentoService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Uso interno do sincronizacao-service, que valida a filial do token de caixa antes de chamar. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAuthority('VENDAS_PDV_OPERAR')")
@RequiredArgsConstructor
public class PdvOrcamentoController {

    private final PdvOrcamentoService service;

    @GetMapping("/pdv-orcamentos")
    public List<PdvOrcamentoResponse> aprovados(@RequestParam Long empresaId) {
        return service.aprovados(empresaId);
    }

    @PostMapping("/pdv-orcamentos/{id}/reservar")
    public PdvOrcamentoResponse reservar(@PathVariable Long id, @RequestParam Long empresaId,
            @RequestParam String referencia) {
        return service.reservar(empresaId, id, referencia);
    }

    @PostMapping("/pdv-orcamentos/{id}/liberar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void liberar(@PathVariable Long id, @RequestParam Long empresaId, @RequestParam String referencia) {
        service.liberar(empresaId, id, referencia);
    }

    @GetMapping("/pdv-vendedores")
    public List<PdvVendedorResponse> vendedores() {
        return service.vendedores();
    }
}
