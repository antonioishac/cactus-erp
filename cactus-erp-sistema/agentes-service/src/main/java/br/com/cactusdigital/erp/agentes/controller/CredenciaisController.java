package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.CredenciaisResponse;
import br.com.cactusdigital.erp.agentes.dto.CredencialRequest;
import br.com.cactusdigital.erp.agentes.dto.CredencialResponse;
import br.com.cactusdigital.erp.agentes.dto.CustosResponse;
import br.com.cactusdigital.erp.agentes.dto.PrecoModeloRequest;
import br.com.cactusdigital.erp.agentes.dto.TesteConexaoResponse;
import br.com.cactusdigital.erp.agentes.service.CustoModeloService;
import br.com.cactusdigital.erp.agentes.service.CredencialService;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes/credenciais")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
@Tag(name = "Chave própria de IA (BYOK)", description = "A empresa traz a chave do provedor de IA em nuvem; ela é guardada cifrada e nunca devolvida")
public class CredenciaisController {

    private final CredencialService servico;
    private final EscopoUsuario escopo;
    private final CustoModeloService custos;

    @GetMapping("/custos")
    @Operation(summary = "Consumo e custo do mês por modelo, com a tabela de preços da empresa")
    public CustosResponse custos() {
        return custos.doMes(escopo.empresaId());
    }

    @PutMapping("/precos")
    @Operation(summary = "Definir o preço (R$ por milhão de tokens) de um modelo")
    public CustosResponse salvarPreco(@Valid @RequestBody PrecoModeloRequest pedido) {
        return custos.salvarPreco(escopo.empresaId(), pedido);
    }

    @DeleteMapping("/precos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover o preço de um modelo")
    public void removerPreco(@PathVariable Long id) {
        custos.removerPreco(escopo.empresaId(), id);
    }

    @GetMapping
    @Operation(summary = "Credencial da empresa (chave mascarada) e consumo do mês")
    public CredenciaisResponse listar() {
        return servico.listar(escopo.empresaId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastrar a chave própria", description = "Uma credencial por empresa. OPENAI_COMPATIVEL exige URL base https pública (anti-SSRF).")
    public CredencialResponse criar(@Valid @RequestBody CredencialRequest pedido) {
        return servico.criar(escopo.empresaId(), pedido);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Alterar/trocar a chave", description = "Chave vazia mantém a atual; ativa=false volta ao modelo padrão sem apagar")
    public CredencialResponse atualizar(@PathVariable Long id, @Valid @RequestBody CredencialRequest pedido) {
        return servico.atualizar(escopo.empresaId(), id, pedido);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover a chave própria")
    public void remover(@PathVariable Long id) {
        servico.remover(escopo.empresaId(), id);
    }

    @PostMapping("/{id}/testar")
    @Operation(summary = "Testar a conexão", description = "Uma chamada mínima ao provedor; a resposta nunca traz o corpo do provedor nem a chave")
    public TesteConexaoResponse testar(@PathVariable Long id) {
        return servico.testar(escopo.empresaId(), id);
    }
}
