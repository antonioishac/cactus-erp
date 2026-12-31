package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.CancelarPedidoRequest;
import br.com.cactusdigital.erp.loja.dto.PedidoResponse;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.mapper.LojaVirtualMapper;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pedido — fica atrás do RBAC de sempre (diferente de {@code Carrinho}), ver Javadoc de
 * {@link Pedido}. {@code AGUARDANDO_PAGAMENTO} → {@code PAGO} → {@code EM_SEPARACAO} →
 * {@code ENVIADO} → {@code ENTREGUE}, com {@code CANCELADO} possível a qualquer momento
 * antes de {@code ENVIADO}.
 */
@Service
@RequiredArgsConstructor
public class PedidoService {

    private final PedidoRepository repository;
    private final br.com.cactusdigital.erp.loja.config.EscopoLoja escopo;
    private final br.com.cactusdigital.erp.loja.repository.CarrinhoRepository carrinhoRepository;
    private final VarianteProdutoLojaService varianteService;
    private final NotificacaoPedidoService notificacaoService;
    private final ReembolsoPagamentoService reembolsoService;
    private final ReembolsoGateway reembolsoGateway;
    private final CupomService cupomService;
    private final IntegracaoEstoqueService integracaoEstoque;
    private final IntegracaoFinanceiraService integracaoFinanceira;
    private final LojaVirtualMapper mapper;
    private final PushService pushService;
    private final br.com.cactusdigital.erp.loja.repository.EntregadorRepository entregadores;
    private final FidelidadeService fidelidade;

    @Transactional(readOnly = true)
    public Page<PedidoResponse> listar(Long lojaId, Pageable pageable) {
        lojaId = escopo.resolver(lojaId);
        Page<Pedido> pagina = lojaId != null ? repository.findByLojaId(lojaId, pageable) : repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, Pedido::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public PedidoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /**
     * Ação manual/webhook-ready — nesta fatia não existe gateway de pagamento real
     * integrado (ver CLAUDE.md, "Controle financeiro"), então esta é a única forma de
     * marcar um pedido como pago. Quando um gateway real existir, o webhook dele chama
     * este mesmo endpoint (ou um equivalente autenticado por assinatura do provedor).
     * Debita o estoque físico de cada variante e libera a reserva correspondente na mesma
     * chamada (ver {@code VarianteProdutoLojaService#confirmarConsumo}) — só aqui, não na
     * criação do pedido nem no carrinho (ver Javadoc de {@link CarrinhoService}).
     */
    @Transactional
    public PedidoResponse confirmarPagamento(Long id) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedido.AGUARDANDO_PAGAMENTO);

        baixar(pedido);
        pedido.setSituacao(SituacaoPedido.PAGO);
        notificacaoService.registrar(pedido, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_PAGO);
        pedido.setDataPagamento(Instant.now());
        return mapper.toResponse(pedido);
    }

    /**
     * Pagamento na entrega: o pedido é confirmado no checkout (baixa estoque e abre o título a receber) e fica
     * {@code PAGO} = liberado para preparo, sem {@code dataPagamento} nem aviso de pagamento; o dinheiro entra
     * em {@link #marcarEntregue}.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void liberarNaEntrega(Pedido pedido) {
        baixar(pedido);
        pedido.setSituacao(SituacaoPedido.PAGO);
    }

    private void baixar(Pedido pedido) {
        for (ItemPedido item : pedido.getItens()) {
            varianteService.confirmarConsumo(item.getVarianteProdutoLojaId(), item.getQuantidade());
        }
        integracaoEstoque.registrarVenda(pedido);
        integracaoFinanceira.registrarVenda(pedido);
    }

    @Transactional
    public PedidoResponse marcarEmSeparacao(Long id) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedido.PAGO);
        pedido.setSituacao(SituacaoPedido.EM_SEPARACAO);
        pushService.etapa(pedido, br.com.cactusdigital.erp.loja.entity.EtapaDelivery.EM_PREPARO);
        return mapper.toResponse(pedido);
    }

    @Transactional
    public PedidoResponse marcarEnviado(Long id, br.com.cactusdigital.erp.loja.dto.EnvioPedidoRequest envio) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedido.EM_SEPARACAO);
        pedido.setSituacao(SituacaoPedido.ENVIADO);
        pedido.setEtapa(null);
        if (envio != null) {
            pedido.setTransportadora(envio.transportadora());
            pedido.setCodigoRastreio(envio.codigoRastreio());
        }
        notificacaoService.registrar(pedido, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_ENVIADO);
        return mapper.toResponse(pedido);
    }

    /** Etapa de delivery de um pedido pago; ajusta a situação equivalente (ver {@code EtapaDelivery}). */
    @Transactional
    public PedidoResponse marcarEtapa(Long id, br.com.cactusdigital.erp.loja.entity.EtapaDelivery etapa) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        if (pedido.getSituacao() != SituacaoPedido.PAGO && pedido.getSituacao() != SituacaoPedido.EM_SEPARACAO) {
            throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        reembolsoGateway.exigirSemReembolsoEmCurso(id);
        if (etapa == br.com.cactusdigital.erp.loja.entity.EtapaDelivery.SAIU_PARA_ENTREGA) {
            if (FreteService.RETIRADA_NA_LOJA.equals(pedido.getServicoFrete())) {
                throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
            }
            pedido.setSituacao(SituacaoPedido.ENVIADO);
            pedido.setEtapa(etapa);
            notificacaoService.registrar(pedido, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_ENVIADO);
        } else {
            pedido.setSituacao(SituacaoPedido.EM_SEPARACAO);
        }
        pedido.setEtapa(etapa);
        pushService.etapa(pedido, etapa);
        return mapper.toResponse(pedido);
    }

    @Transactional(readOnly = true)
    public br.com.cactusdigital.erp.loja.dto.AcompanhamentoPedidoResponse acompanhar(String tokenCarrinho) {
        var carrinho = carrinhoRepository.findByToken(tokenCarrinho)
                .orElseThrow(() -> br.com.cactusdigital.erp.common.exception.NotFoundException.of("Carrinho", tokenCarrinho));
        Pedido p = repository.findByCarrinhoId(carrinho.getId())
                .orElseThrow(() -> br.com.cactusdigital.erp.common.exception.NotFoundException.of("Pedido do carrinho", tokenCarrinho));
        return new br.com.cactusdigital.erp.loja.dto.AcompanhamentoPedidoResponse(p.getId(), p.getSituacao(), p.getValorTotal(),
                p.getServicoFrete(), p.getPrazoFreteDias(), p.getTransportadora(), p.getCodigoRastreio(), p.getDataCriacao(),
                p.getEtapa(), p.getTempoEstimadoMin(), p.getFormaPagamento(), p.getTrocoPara(),
                p.getEntregadorId() == null ? null
                        : entregadores.findById(p.getEntregadorId()).map(br.com.cactusdigital.erp.loja.entity.Entregador::getNome).orElse(null),
                p.getSituacao() == SituacaoPedido.ENTREGUE || p.getSituacao() == SituacaoPedido.CANCELADO ? null : p.getCodigoEntrega());
    }

    @Transactional
    public PedidoResponse marcarEntregue(Long id) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        // Retirada no balcão: o pedido pronto vai direto para entregue, sem passar por ENVIADO.
        boolean retiradaPronta = pedido.getSituacao() == SituacaoPedido.EM_SEPARACAO
                && pedido.getEtapa() == br.com.cactusdigital.erp.loja.entity.EtapaDelivery.PRONTO
                && FreteService.RETIRADA_NA_LOJA.equals(pedido.getServicoFrete());
        if (!retiradaPronta) {
            exigirSituacao(pedido, SituacaoPedido.ENVIADO);
        }
        pedido.setSituacao(SituacaoPedido.ENTREGUE);
        pedido.setEtapa(null);
        pedido.setDataEntrega(Instant.now());
        if (pedido.getFormaPagamento().naEntrega() && pedido.getDataPagamento() == null) {
            pedido.setDataPagamento(pedido.getDataEntrega());
        }
        fidelidade.pedidoEntregue(pedido);
        notificacaoService.registrar(pedido, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_ENTREGUE);
        return mapper.toResponse(pedido);
    }

    /**
     * Só antes de {@code ENVIADO} — depois disso a mercadoria já saiu, cancelamento
     * exigiria fluxo de devolução (fora de escopo). Devolve o estoque de cada item
     * conforme a situação anterior: se ainda {@code AGUARDANDO_PAGAMENTO}, o estoque físico
     * nunca tinha sido debitado, então só libera a reserva
     * ({@code VarianteProdutoLojaService#liberarReserva}); se já {@code PAGO}/
     * {@code EM_SEPARACAO}, o estoque físico já foi debitado em {@link #confirmarPagamento}
     * e precisa voltar de verdade ({@code VarianteProdutoLojaService#devolverEstoque}).
     */
    public PedidoResponse cancelar(Long id, CancelarPedidoRequest request) {
        return reembolsoGateway.executar(() -> cancelarNaTransacao(id, request));
    }

    private PedidoResponse cancelarNaTransacao(Long id, CancelarPedidoRequest request) {
        Pedido pedido = buscarEntidadeParaAtualizar(id);
        SituacaoPedido situacaoAnterior = pedido.getSituacao();
        // na entrega e ainda não recebido: o comprador pode recusar com o pedido já na rua
        boolean recusaNaPorta = situacaoAnterior == SituacaoPedido.ENVIADO && pedido.getFormaPagamento().naEntrega();
        if (situacaoAnterior == SituacaoPedido.ENVIADO && !recusaNaPorta || situacaoAnterior == SituacaoPedido.ENTREGUE
                || situacaoAnterior == SituacaoPedido.CANCELADO || situacaoAnterior == SituacaoPedido.DEVOLVIDO) {
            throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }

        for (ItemPedido item : pedido.getItens()) {
            if (situacaoAnterior == SituacaoPedido.AGUARDANDO_PAGAMENTO) {
                varianteService.liberarReserva(item.getVarianteProdutoLojaId(), item.getQuantidade());
            } else {
                varianteService.devolverEstoque(item.getVarianteProdutoLojaId(), item.getQuantidade());
            }
        }

        if (situacaoAnterior != SituacaoPedido.AGUARDANDO_PAGAMENTO) {
            reembolsoService.reembolsarPedido(pedido.getId());
        }
        if (pedido.getCupomCodigo() != null) {
            cupomService.devolverUso(pedido.getLojaId(), pedido.getCupomCodigo());
        }
        integracaoEstoque.registrarEstorno(pedido);
        integracaoFinanceira.registrarCancelamento(pedido);
        fidelidade.estornar(pedido, java.math.BigDecimal.ONE, "Cancelamento");
        pedido.setSituacao(SituacaoPedido.CANCELADO);
        pedido.setEtapa(null);
        pedido.setMotivoCancelamento(request.motivo());
        notificacaoService.registrar(pedido, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_CANCELADO);
        return mapper.toResponse(pedido);
    }

    private void exigirSituacao(Pedido pedido, SituacaoPedido esperada) {
        reembolsoGateway.exigirSemReembolsoEmCurso(pedido.getId());
        if (pedido.getSituacao() != esperada) {
            throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
    }

    Pedido buscarEntidadeParaAtualizar(Long id) {
        Pedido pedido = repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Pedido", id));
        escopo.exigir(pedido.getLojaId());
        return pedido;
    }

    Pedido buscarEntidade(Long id) {
        Pedido pedido = repository.findById(id).orElseThrow(() -> NotFoundException.of("Pedido", id));
        escopo.exigir(pedido.getLojaId());
        return pedido;
    }
}
