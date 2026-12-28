package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.ConfirmarAcessoRequest;
import br.com.cactusdigital.erp.loja.dto.MeuPedidoResponse;
import br.com.cactusdigital.erp.loja.dto.PedirAcessoRequest;
import br.com.cactusdigital.erp.loja.dto.SessaoClienteResponse;
import br.com.cactusdigital.erp.loja.service.ContaClienteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Conta do comprador (público)")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}")
@RequiredArgsConstructor
public class ContaClienteController {

    private static final String SESSAO = "X-Sessao-Cliente";

    private final ContaClienteService service;

    @Operation(summary = "Pedir o link de acesso por e-mail", description = "Responde 202 exista ou não o cliente")
    @PostMapping("/acesso")
    public ResponseEntity<Void> pedirAcesso(@PathVariable String subdominio, @Valid @RequestBody PedirAcessoRequest request) {
        service.pedirAcesso(subdominio, request.email());
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Trocar o link por uma sessão")
    @PostMapping("/acesso/confirmar")
    public SessaoClienteResponse confirmar(@PathVariable String subdominio, @Valid @RequestBody ConfirmarAcessoRequest request) {
        return new SessaoClienteResponse(service.confirmar(subdominio, request.token()));
    }

    @Operation(summary = "Trocar e-mail + código de 6 dígitos por uma sessão (app)")
    @PostMapping("/acesso/codigo")
    public SessaoClienteResponse confirmarCodigo(
            @PathVariable String subdominio, @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.ConfirmarCodigoRequest request) {
        return new SessaoClienteResponse(service.confirmarCodigo(subdominio, request.email(), request.codigo()));
    }

    @Operation(summary = "Pedidos do comprador da sessão, mais recentes primeiro")
    @GetMapping("/meus-pedidos")
    public PageResponse<MeuPedidoResponse> pedidos(
            @PathVariable String subdominio, @RequestHeader(value = SESSAO, required = false) String sessao,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.pedidos(subdominio, sessao, pageable));
    }

    @Operation(summary = "Pedir a devolução de um pedido próprio")
    @PostMapping("/meus-pedidos/{pedidoId}/devolucao")
    public ResponseEntity<Void> devolver(
            @PathVariable String subdominio, @PathVariable Long pedidoId,
            @RequestHeader(value = SESSAO, required = false) String sessao,
            @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.SolicitarDevolucaoRequest request) {
        service.pedirDevolucao(subdominio, sessao, pedidoId, request);
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Avaliar um produto de um pedido entregue")
    @PostMapping("/meus-pedidos/{pedidoId}/avaliacoes")
    public ResponseEntity<Void> avaliar(
            @PathVariable String subdominio, @PathVariable Long pedidoId,
            @RequestHeader(value = SESSAO, required = false) String sessao,
            @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.AvaliarRequest request) {
        service.avaliar(subdominio, sessao, pedidoId, request);
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).build();
    }

    @Operation(summary = "Meus dados (LGPD)", description = "Tudo o que a loja guarda do comprador da sessão")
    @GetMapping("/meus-dados")
    public br.com.cactusdigital.erp.loja.dto.MeusDadosResponse meusDados(
            @PathVariable String subdominio, @RequestHeader(value = SESSAO, required = false) String sessao) {
        return service.meusDados(subdominio, sessao);
    }

    @Operation(summary = "Excluir minha conta (LGPD)",
            description = "Apaga a identidade, avaliações, mensagens e acessos; os pedidos ficam sem identificação. 422 com pedido ou devolução em andamento")
    @org.springframework.web.bind.annotation.DeleteMapping("/minha-conta")
    public ResponseEntity<Void> excluirConta(
            @PathVariable String subdominio, @RequestHeader(value = SESSAO, required = false) String sessao) {
        service.excluirConta(subdominio, sessao);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Encerrar a sessão")
    @PostMapping("/sair")
    public ResponseEntity<Void> sair(@PathVariable String subdominio, @RequestHeader(value = SESSAO, required = false) String sessao) {
        service.sair(subdominio, sessao);
        return ResponseEntity.noContent().build();
    }
}
