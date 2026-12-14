package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.Cobranca;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.EventoPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.Resultado;
import br.com.cactusdigital.erp.loja.gateway.WebhookRequest;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pagamento online do pedido: cria a cobrança no gateway ativo (pelo token do carrinho, a credencial do comprador
 * anônimo) e processa o webhook do provedor — assinado, idempotente por (gateway, referência) e serializado por
 * {@code FOR UPDATE}. Aprovação confirma o pagamento do pedido (baixa de estoque) pelo mesmo caminho do manual.
 */
@Slf4j
@Service
public class PagamentoService {

    private final CarrinhoRepository carrinhoRepository;
    private final PedidoRepository pedidoRepository;
    private final PagamentoPedidoRepository pagamentoRepository;
    private final PedidoService pedidoService;
    private final ReembolsoPagamentoService reembolsoService;
    private final Map<String, GatewayPagamento> gateways;
    private final String gatewayAtivo;

    public PagamentoService(CarrinhoRepository carrinhoRepository, PedidoRepository pedidoRepository,
            PagamentoPedidoRepository pagamentoRepository, PedidoService pedidoService,
            ReembolsoPagamentoService reembolsoService, List<GatewayPagamento> gateways,
            @Value("${cactus.loja.pagamento.gateway:SIMULADOR}") String gatewayAtivo) {
        this.carrinhoRepository = carrinhoRepository;
        this.pedidoRepository = pedidoRepository;
        this.pagamentoRepository = pagamentoRepository;
        this.pedidoService = pedidoService;
        this.reembolsoService = reembolsoService;
        this.gateways = gateways.stream().collect(Collectors.toMap(GatewayPagamento::nome, Function.identity()));
        this.gatewayAtivo = gatewayAtivo;
    }

    /** Cria (ou devolve a já pendente) cobrança do pedido gerado por este carrinho. */
    @Transactional
    public PagamentoResponse iniciar(String tokenCarrinho) {
        var carrinho = carrinhoRepository.findByToken(tokenCarrinho)
                .orElseThrow(() -> NotFoundException.of("Carrinho", tokenCarrinho));
        Pedido pedido = pedidoRepository.findByCarrinhoId(carrinho.getId())
                .orElseThrow(() -> NotFoundException.of("Pedido do carrinho", tokenCarrinho));
        if (pedido.getSituacao() != SituacaoPedido.AGUARDANDO_PAGAMENTO) {
            throw new BusinessException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        PagamentoPedido existente = pagamentoRepository
                .findFirstByPedidoIdAndSituacao(pedido.getId(), SituacaoPagamento.PENDENTE).orElse(null);
        if (existente != null) {
            return paraResposta(existente);
        }

        GatewayPagamento gateway = gateway(gatewayAtivo);
        Cobranca cobranca = gateway.criarCobranca(pedido.getId(), pedido.getFormaPagamento(), pedido.getValorTotal());
        PagamentoPedido pagamento = pagamentoRepository.save(PagamentoPedido.builder()
                .pedidoId(pedido.getId())
                .gateway(gateway.nome())
                .referenciaExterna(cobranca.referenciaExterna())
                .formaPagamento(pedido.getFormaPagamento())
                .valor(pedido.getValorTotal())
                .codigoPagamento(cobranca.codigoPagamento())
                .build());
        return paraResposta(pagamento);
    }

    /**
     * Processa um webhook. Assinatura inválida → 401; corpo ilegível → 400; referência desconhecida → 404; evento já
     * processado → no-op (idempotente). Uma aprovação que chega depois do pedido ter sido cancelado fica registrada
     * como APROVADO no pagamento e deve ser reembolsada (E1: reembolso ainda não implementado).
     */
    @Transactional
    public void processarWebhook(String nomeGateway, WebhookRequest requisicao) {
        GatewayPagamento gateway = gateway(nomeGateway);
        if (!gateway.assinaturaValida(requisicao)) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ASSINATURA_INVALIDA);
        }
        EventoPagamento evento = gateway.interpretar(requisicao);
        if (evento == null) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_EVENTO_INVALIDO);
        }
        PagamentoPedido pagamento = pagamentoRepository.buscarParaAtualizar(gateway.nome(), evento.referenciaExterna())
                .orElseThrow(() -> NotFoundException.of("Pagamento", evento.referenciaExterna()));
        if (pagamento.getSituacao() != SituacaoPagamento.PENDENTE) {
            return;
        }
        if (evento.resultado() == Resultado.RECUSADO) {
            pagamento.setSituacao(SituacaoPagamento.RECUSADO);
            return;
        }
        pagamento.setSituacao(SituacaoPagamento.APROVADO);
        Pedido pedido = pedidoRepository.buscarParaAtualizar(pagamento.getPedidoId()).orElseThrow();
        if (pedido.getSituacao() == SituacaoPedido.AGUARDANDO_PAGAMENTO) {
            pedidoService.confirmarPagamento(pedido.getId());
        } else {
            // Aprovação tardia (pedido cancelado/enviado entretanto): o dinheiro entrou e a mercadoria não vai — devolve.
            log.warn("Pagamento {} aprovado com o pedido {} já {} — reembolsando", pagamento.getId(), pedido.getId(), pedido.getSituacao());
            reembolsoService.reembolsar(pagamento);
        }
    }

    private GatewayPagamento gateway(String nome) {
        GatewayPagamento gateway = gateways.get(nome);
        if (gateway == null) {
            throw NotFoundException.of("Gateway de pagamento", nome);
        }
        return gateway;
    }

    private PagamentoResponse paraResposta(PagamentoPedido p) {
        return new PagamentoResponse(p.getId(), p.getPedidoId(), p.getGateway(), p.getReferenciaExterna(),
                p.getFormaPagamento(), p.getValor(), p.getSituacao(), p.getCodigoPagamento());
    }
}
