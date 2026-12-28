package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.FidelidadeDtos;
import br.com.cactusdigital.erp.loja.service.FidelidadeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Fidelidade (painel)")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/fidelidade")
@RequiredArgsConstructor
public class FidelidadeController {

    private final FidelidadeService service;

    @GetMapping("/programa")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public FidelidadeDtos.Programa programa(@PathVariable Long lojaId) {
        return service.programa(lojaId);
    }

    @PutMapping("/programa")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public FidelidadeDtos.Programa salvar(@PathVariable Long lojaId, @Valid @RequestBody FidelidadeDtos.Programa request) {
        return service.salvar(lojaId, request);
    }

    @GetMapping("/contas")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<FidelidadeDtos.Conta> contas(@PathVariable Long lojaId) {
        return service.contas(lojaId);
    }

    @GetMapping("/contas/{clienteId}/extrato")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<FidelidadeDtos.Lancamento> extrato(@PathVariable Long lojaId, @PathVariable Long clienteId) {
        return service.extrato(lojaId, clienteId);
    }
}
