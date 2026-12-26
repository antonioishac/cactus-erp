package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.estoque.dto.EnderecoRequest;
import br.com.cactusdigital.erp.estoque.dto.EnderecoResponse;
import br.com.cactusdigital.erp.estoque.dto.LocalizacaoResponse;
import br.com.cactusdigital.erp.estoque.dto.MovimentacaoEnderecoRequest;
import br.com.cactusdigital.erp.estoque.dto.SugestaoEnderecoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEnderecadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEnderecoRequest;
import br.com.cactusdigital.erp.estoque.service.EnderecoEstoqueService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Endereços de Estoque", description = "Endereçamento opcional por depósito")
@RestController
@RequestMapping("/api/v1/enderecos")
@RequiredArgsConstructor
public class EnderecoEstoqueController {

    private final EnderecoEstoqueService service;

    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<EnderecoResponse> listar(@RequestParam Long depositoId) {
        return service.listar(depositoId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public EnderecoResponse criar(@Valid @RequestBody EnderecoRequest request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public EnderecoResponse atualizar(@PathVariable Long id, @Valid @RequestBody EnderecoRequest request) {
        return service.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }

    @GetMapping("/saldos")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public SaldoEnderecadoResponse saldos(@RequestParam Long produtoId, @RequestParam Long depositoId) {
        return service.saldos(produtoId, depositoId);
    }

    @GetMapping("/sugestao")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<SugestaoEnderecoResponse> sugerir(@RequestParam Long produtoId, @RequestParam Long depositoId) {
        return service.sugerir(produtoId, depositoId);
    }

    @GetMapping("/localizacoes")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<LocalizacaoResponse> localizar(@RequestParam Long empresaId, @RequestParam List<Long> produtoIds) {
        return service.localizar(empresaId, produtoIds);
    }

    @PostMapping("/movimentacoes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public void mover(@Valid @RequestBody MovimentacaoEnderecoRequest request) {
        service.mover(request);
    }

    @PutMapping("/{id}/saldo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public void definirSaldo(@PathVariable Long id, @Valid @RequestBody SaldoEnderecoRequest request) {
        service.definirSaldo(id, request);
    }
}
