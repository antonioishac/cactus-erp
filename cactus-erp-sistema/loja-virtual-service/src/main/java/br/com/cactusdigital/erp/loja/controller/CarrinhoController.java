package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.AdicionarItemCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.AtualizarItemCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.CarrinhoResponse;
import br.com.cactusdigital.erp.loja.dto.CriarCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.FinalizarCompraRequest;
import br.com.cactusdigital.erp.loja.dto.ItemCarrinhoResponse;
import br.com.cactusdigital.erp.loja.dto.PedidoResponse;
import br.com.cactusdigital.erp.loja.service.CarrinhoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rotas PÚBLICAS (sem Bearer OAuth2) — {@code ResourceServerConfig} libera
 * {@code /api/v1/carrinhos/**} inteiro, o {@code token} do carrinho é a própria
 * credencial de posse. Ver Javadoc de {@code Carrinho} e CLAUDE.md ("Fase 13,
 * sub-fase 2 — decisão de segurança"). Nenhum método aqui tem {@code @PreAuthorize},
 * de propósito.
 */
@Tag(name = "Carrinho (público)", description = "Sem autenticação — o token do carrinho é a própria credencial. Comprador anônimo da loja usa estas rotas direto")
@RestController
@RequestMapping("/api/v1/carrinhos")
@RequiredArgsConstructor
public class CarrinhoController {

    private final CarrinhoService service;
    private final br.com.cactusdigital.erp.loja.service.PedidoService pedidoService;
    private final br.com.cactusdigital.erp.loja.service.FreteService freteService;

    @Operation(summary = "Criar carrinho", description = "Devolve um token — guarde-o, é a única forma de operar este carrinho depois")
    @ApiResponse(responseCode = "201", description = "Carrinho criado")
    @PostMapping
    public ResponseEntity<CarrinhoResponse> criar(@Valid @RequestBody CriarCarrinhoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Cotar frete do carrinho", description = "Retirada na loja (grátis) + opções do provedor para o CEP. O preço é sempre recalculado no checkout")
    @GetMapping("/{token}/frete")
    public java.util.List<br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete> cotarFrete(
            @PathVariable String token, @org.springframework.web.bind.annotation.RequestParam(required = false) String cep,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String cupom,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String bairro) {
        return freteService.cotar(token, cep, cupom, bairro);
    }

    @Operation(summary = "Buscar carrinho pelo token")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Carrinho encontrado"),
            @ApiResponse(responseCode = "404", description = "Carrinho não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{token}")
    public CarrinhoResponse buscarPorToken(@PathVariable String token) {
        return service.buscarPorToken(token);
    }

    @Operation(summary = "Adicionar item ao carrinho", description = "precoUnitario é capturado no momento (preço promocional se houver) — não muda retroativamente")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Item adicionado"),
            @ApiResponse(responseCode = "404", description = "Carrinho ou variante não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Carrinho já finalizado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Estoque insuficiente", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{token}/itens")
    public ResponseEntity<ItemCarrinhoResponse> adicionarItem(@PathVariable String token, @Valid @RequestBody AdicionarItemCarrinhoRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Sessao-Cliente", required = false) String sessao) {
        ItemCarrinhoResponse item = service.adicionarItem(token, request);
        if (sessao != null) {
            service.vincularComprador(token, sessao);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(item);
    }

    @Operation(summary = "Atualizar quantidade de um item do carrinho")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Item atualizado"),
            @ApiResponse(responseCode = "404", description = "Carrinho ou item não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Carrinho já finalizado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/{token}/itens/{itemId}")
    public ItemCarrinhoResponse atualizarItem(@PathVariable String token, @PathVariable Long itemId, @Valid @RequestBody AtualizarItemCarrinhoRequest request) {
        return service.atualizarItem(token, itemId, request);
    }

    @Operation(summary = "Remover item do carrinho")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Item removido"),
            @ApiResponse(responseCode = "404", description = "Carrinho ou item não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Carrinho já finalizado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/{token}/itens/{itemId}")
    public ResponseEntity<Void> removerItem(@PathVariable String token, @PathVariable Long itemId) {
        service.removerItem(token, itemId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Informar e-mail de contato", description = "Opcional: habilita um único lembrete por e-mail se o carrinho for abandonado")
    @PutMapping("/{token}/contato")
    public ResponseEntity<Void> informarContato(@PathVariable String token,
            @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.ContatoCarrinhoRequest request) {
        service.informarContato(token, request.email());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Recuperar o carrinho pelo link do e-mail",
            description = "Reabre o carrinho abandonado, reservando de novo o que ainda há em estoque")
    @PostMapping("/lembretes/recuperar")
    public CarrinhoResponse recuperar(@Valid @RequestBody br.com.cactusdigital.erp.loja.dto.LembreteTokenRequest request) {
        return service.recuperar(request.token());
    }

    @Operation(summary = "Não receber mais lembretes de carrinho desta loja")
    @PostMapping("/lembretes/descadastro")
    public ResponseEntity<Void> descadastrar(@Valid @RequestBody br.com.cactusdigital.erp.loja.dto.LembreteTokenRequest request) {
        service.descadastrarLembretes(request.token());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Acompanhar pedido", description = "Visão pública mínima do pedido gerado por este carrinho (situação, prazo, rastreio); sem dados pessoais")
    @GetMapping("/{token}/acompanhamento")
    public br.com.cactusdigital.erp.loja.dto.AcompanhamentoPedidoResponse acompanhar(@PathVariable String token) {
        return pedidoService.acompanhar(token);
    }

    @Operation(summary = "Abandonar carrinho", description = "Libera a reserva de estoque de todos os itens e marca o carrinho ABANDONADO — use quando o comprador desiste antes do checkout")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Carrinho abandonado"),
            @ApiResponse(responseCode = "404", description = "Carrinho não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Carrinho já finalizado/abandonado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{token}/abandonar")
    public ResponseEntity<Void> abandonar(@PathVariable String token) {
        service.abandonar(token);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Finalizar compra (checkout)", description = "Guest checkout — capta identidade/entrega inline, converte o carrinho num Pedido AGUARDANDO_PAGAMENTO. Nenhum gateway de pagamento é chamado aqui")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pedido criado"),
            @ApiResponse(responseCode = "404", description = "Carrinho não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Carrinho já finalizado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Carrinho vazio", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{token}/finalizar-compra")
    public ResponseEntity<PedidoResponse> finalizarCompra(@PathVariable String token, @Valid @RequestBody FinalizarCompraRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Sessao-Cliente", required = false) String sessao) {
        // Dois checkouts do mesmo e-mail em paralelo (duas abas, duplo clique) disputam a criação do cliente da loja
        // (UNIQUE loja+email / deadlock de gap lock). A transação perdedora foi desfeita por inteiro; repetir vê o
        // cliente já criado e segue normalmente.
        for (int tentativa = 1; ; tentativa++) {
            try {
                return ResponseEntity.status(HttpStatus.CREATED).body(service.finalizarCompra(token, request, sessao));
            } catch (org.springframework.dao.DataIntegrityViolationException
                    | org.springframework.dao.ConcurrencyFailureException e) {
                if (tentativa >= 3) {
                    throw e;
                }
            }
        }
    }
}
