package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.AdicionarItemCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.AtualizarItemCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.CarrinhoResponse;
import br.com.cactusdigital.erp.loja.dto.CriarCarrinhoRequest;
import br.com.cactusdigital.erp.loja.dto.FinalizarCompraRequest;
import br.com.cactusdigital.erp.loja.dto.ItemCarrinhoResponse;
import br.com.cactusdigital.erp.loja.dto.PedidoResponse;
import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.mapper.LojaVirtualMapper;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.ItemCarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Carrinho — SEM autenticação OAuth2, ver Javadoc de {@link Carrinho} e CLAUDE.md
 * ("Fase 13, sub-fase 2 — decisão de segurança"). {@code token} (UUID) é a própria
 * credencial de posse.
 * <p>
 * <b>Reserva real (Fase 13, sub-fase 4)</b>: adicionar/atualizar/remover item reserva ou
 * libera {@code VarianteProdutoLoja.estoqueReservado} de verdade (lock pessimista, ver
 * {@code VarianteProdutoLojaRepository#buscarParaAtualizarEstoque}) — substitui o
 * "soft check" da sub-fase 2, que permitia dois carrinhos concorrentes passarem juntos na
 * checagem pro mesmo estoque. O estoque físico ({@code estoqueQuantidade}) só é debitado
 * na confirmação de pagamento (ver {@code PedidoService#confirmarPagamento}); até lá, a
 * quantidade fica só reservada, indisponível pra outro carrinho mas ainda no saldo físico.
 * Carrinho abandonado (nunca finalizado) precisa liberar a reserva em algum momento — ver
 * {@link CarrinhoExpiracaoService}.
 */
@Service
@RequiredArgsConstructor
public class CarrinhoService {

    private final CarrinhoRepository repository;
    private final ItemCarrinhoRepository itemRepository;
    private final PedidoRepository pedidoRepository;
    private final VarianteProdutoLojaService varianteService;
    private final ClienteLojaService clienteLojaService;
    private final FreteService freteService;
    private final PlatformTransactionManager gerenciadorTransacao;
    private final CupomService cupomService;
    private final NotificacaoPedidoService notificacaoService;
    private final LojaVirtualMapper mapper;
    private final OpcaoProdutoService opcaoService;
    private final OfertaService ofertaService;
    private final FuncionamentoService funcionamentoService;
    private final ConfigPagamentoService configPagamentoService;
    private final PedidoService pedidoService;
    private final FidelidadeService fidelidade;
    private final EntregaService entregaService;
    private final ContaClienteService contaCliente;
    private final br.com.cactusdigital.erp.loja.repository.ClienteLojaRepository clienteLojaRepository;

    @Transactional
    public CarrinhoResponse criar(CriarCarrinhoRequest request) {
        Carrinho carrinho = Carrinho.builder()
                .lojaId(request.lojaId())
                .token(UUID.randomUUID().toString())
                .build();
        return mapper.toResponse(repository.save(carrinho));
    }

    @Transactional
    public CarrinhoResponse buscarPorToken(String token) {
        Carrinho carrinho = buscarEntidade(token);
        if (carrinho.getSituacao() != SituacaoCarrinho.ABERTO) {
            return mapper.toResponse(carrinho);
        }
        repreçar(carrinho);
        var combos = ofertaService.combos(carrinho.getLojaId(), carrinho.getItens());
        var r = mapper.toResponse(carrinho);
        return new CarrinhoResponse(r.id(), r.lojaId(), r.token(), r.situacao(), r.valorTotal(), r.itens(),
                combos.desconto(), combos.nomes());
    }

    /** Oferta por horário começa e termina com o carrinho aberto: o preço que vale é o do momento. */
    private void repreçar(Carrinho carrinho) {
        var vigentes = ofertaService.horariosVigentes(carrinho.getLojaId());
        for (ItemCarrinho item : carrinho.getItens()) {
            if (item.getAcrescimo() != null) {
                item.setPrecoUnitario(ofertaService.preco(item.getVarianteProdutoLoja(), vigentes).add(item.getAcrescimo()));
            }
        }
    }

    @Transactional
    public ItemCarrinhoResponse adicionarItem(String token, AdicionarItemCarrinhoRequest request) {
        Carrinho carrinho = buscarEntidade(token);
        exigirAberto(carrinho);

        VarianteProdutoLoja variante = varianteService.reservar(request.varianteProdutoLojaId(), request.quantidade());

        if (!variante.getProdutoLoja().getLojaId().equals(carrinho.getLojaId())) {
            throw NotFoundException.of("Variante", request.varianteProdutoLojaId());
        }
        var selecao = opcaoService.resolver(variante.getProdutoLoja().getId(), request.opcoes());
        var base = ofertaService.preco(variante, ofertaService.horariosVigentes(carrinho.getLojaId()));

        ItemCarrinho item = itemRepository.save(ItemCarrinho.builder()
                .carrinho(carrinho)
                .varianteProdutoLoja(variante)
                .quantidade(request.quantidade())
                .precoUnitario(base.add(selecao.acrescimo()))
                .acrescimo(selecao.acrescimo())
                .opcoes(selecao.opcoes())
                .observacao(request.observacao() == null || request.observacao().isBlank() ? null : request.observacao().trim())
                .build());
        carrinho.getItens().add(item);
        return mapper.toResponse(item);
    }

    @Transactional
    public ItemCarrinhoResponse atualizarItem(String token, Long itemId, AtualizarItemCarrinhoRequest request) {
        Carrinho carrinho = buscarEntidade(token);
        exigirAberto(carrinho);
        ItemCarrinho item = buscarItem(carrinho, itemId);
        BigDecimal delta = request.quantidade().subtract(item.getQuantidade());
        varianteService.ajustarReserva(item.getVarianteProdutoLoja().getId(), delta);
        item.setQuantidade(request.quantidade());
        return mapper.toResponse(item);
    }

    @Transactional
    public void removerItem(String token, Long itemId) {
        Carrinho carrinho = buscarEntidade(token);
        exigirAberto(carrinho);
        ItemCarrinho item = buscarItem(carrinho, itemId);
        varianteService.liberarReserva(item.getVarianteProdutoLoja().getId(), item.getQuantidade());
        carrinho.getItens().remove(item);
        itemRepository.delete(item);
    }

    /**
     * Abandono explícito (ex: comprador desiste, frontend chama antes de fechar a aba) —
     * libera a reserva de todos os itens e marca {@code ABANDONADO}. Complementa
     * {@link CarrinhoExpiracaoService}, que cobre o caso sem sinal explícito (aba fechada
     * sem aviso).
     */
    @Transactional
    public void abandonar(String token) {
        Carrinho carrinho = buscarEntidade(token);
        exigirAberto(carrinho);
        for (ItemCarrinho item : carrinho.getItens()) {
            varianteService.liberarReserva(item.getVarianteProdutoLoja().getId(), item.getQuantidade());
        }
        carrinho.setSituacao(SituacaoCarrinho.ABANDONADO);
    }

    /**
     * Checkout — converte o carrinho num {@link Pedido} (snapshot de sku/nome/preço de
     * cada item, ver Javadoc de {@link ItemPedido}), captura/atualiza o
     * {@link ClienteLoja} via guest checkout, marca o carrinho {@code FINALIZADO}.
     * {@code Pedido} nasce {@code AGUARDANDO_PAGAMENTO} — nenhum gateway é chamado
     * aqui, ver Javadoc de {@code PedidoService#confirmarPagamento}.
     */
    public PedidoResponse finalizarCompra(String token, FinalizarCompraRequest request, String sessao) {
        return CotacoesFrete.executar(new TransactionTemplate(gerenciadorTransacao),
                cotacoes -> finalizarNaTransacao(token, request, sessao, cotacoes));
    }

    private PedidoResponse finalizarNaTransacao(String token, FinalizarCompraRequest request, String sessao, CotacoesFrete cotacoes) {
        Carrinho carrinho = buscarEntidade(token);
        exigirAberto(carrinho);
        if (carrinho.getItens().isEmpty()) {
            throw new BusinessException(LojaVirtualErrorCode.CARRINHO_VAZIO);
        }
        if (!funcionamentoService.estado(carrinho.getLojaId()).aberta()) {
            throw new BusinessException(LojaVirtualErrorCode.LOJA_FECHADA);
        }

        if (request.formaPagamento().naEntrega()
                && !configPagamentoService.da(carrinho.getLojaId()).isNaEntregaAtivo()) {
            throw new BusinessException(LojaVirtualErrorCode.FORMA_PAGAMENTO_DESATIVADA);
        }

        repreçar(carrinho);
        ClienteLoja cliente = clienteLojaService.buscarOuCriar(carrinho.getLojaId(), request);

        Pedido pedido = Pedido.builder()
                .lojaId(carrinho.getLojaId())
                .clienteLoja(cliente)
                .carrinhoId(carrinho.getId())
                .logradouroEntrega(request.logradouroEntrega())
                .numeroEntrega(request.numeroEntrega())
                .complementoEntrega(request.complementoEntrega())
                .bairroEntrega(request.bairroEntrega())
                .cepEntrega(request.cepEntrega())
                .municipioEntrega(request.municipioEntrega())
                .ufEntrega(request.ufEntrega())
                .formaPagamento(request.formaPagamento())
                .build();

        BigDecimal subtotal = BigDecimal.ZERO;
        java.util.Map<Long, BigDecimal> subtotalPorCategoria = new java.util.HashMap<>();
        java.util.Map<Long, BigDecimal> subtotalPorProduto = new java.util.HashMap<>();
        for (ItemCarrinho itemCarrinho : carrinho.getItens()) {
            BigDecimal valorTotalItem = itemCarrinho.getPrecoUnitario().multiply(itemCarrinho.getQuantidade());
            pedido.getItens().add(ItemPedido.builder()
                    .pedido(pedido)
                    .varianteProdutoLojaId(itemCarrinho.getVarianteProdutoLoja().getId())
                    .skuSnapshot(itemCarrinho.getVarianteProdutoLoja().getSku())
                    .nomeSnapshot(itemCarrinho.getVarianteProdutoLoja().getProdutoLoja().getNome())
                    .ncmSnapshot(itemCarrinho.getVarianteProdutoLoja().getNcm())
                    .csosnSnapshot(itemCarrinho.getVarianteProdutoLoja().getCsosn())
                    .produtoErpIdSnapshot(itemCarrinho.getVarianteProdutoLoja().getProdutoErpId())
                    .quantidade(itemCarrinho.getQuantidade())
                    .precoUnitario(itemCarrinho.getPrecoUnitario())
                    .valorTotal(valorTotalItem)
                    .opcoes(new java.util.ArrayList<>(itemCarrinho.getOpcoes()))
                    .observacao(itemCarrinho.getObservacao())
                    .build());
            subtotal = subtotal.add(valorTotalItem);
            subtotalPorProduto.merge(itemCarrinho.getVarianteProdutoLoja().getProdutoLoja().getId(), valorTotalItem, BigDecimal::add);
            subtotalPorCategoria.merge(itemCarrinho.getVarianteProdutoLoja().getProdutoLoja().getCategoriaLoja().getId(),
                    valorTotalItem, BigDecimal::add);
        }
        pedido.setValorSubtotal(subtotal);
        var delivery = entregaService.da(carrinho.getLojaId());
        if (delivery.pedidoMinimo() != null && subtotal.compareTo(delivery.pedidoMinimo()) < 0) {
            throw new BusinessException(LojaVirtualErrorCode.PEDIDO_ABAIXO_MINIMO);
        }
        // Com taxa por bairro e sem frete por CEP, omitir o serviço não pode zerar a taxa.
        if (delivery.somenteBairro() && !delivery.bairros().isEmpty()
                && (request.servicoFrete() == null || request.servicoFrete().isBlank())) {
            throw new BusinessException(LojaVirtualErrorCode.ENTREGA_OBRIGATORIA);
        }
        BigDecimal frete = BigDecimal.ZERO;
        if (request.servicoFrete() != null && !request.servicoFrete().isBlank()) {
            var opcao = freteService.resolver(carrinho, request.servicoFrete(), request.cepEntrega(), request.bairroEntrega(), cotacoes);
            frete = opcao.valor();
            pedido.setValorFrete(frete);
            pedido.setServicoFrete(opcao.servico());
            pedido.setPrazoFreteDias(opcao.prazoDias());
            if (FreteService.RETIRADA_NA_LOJA.equals(opcao.servico())) {
                pedido.setTempoEstimadoMin(delivery.tempoRetiradaMin());
            } else {
                Integer doBairro = FreteService.ENTREGA_BAIRRO.equals(opcao.servico())
                        ? EntregaService.bairro(delivery.bairros(), request.bairroEntrega()).map(b -> b.tempoMinutos()).orElse(null)
                        : null;
                pedido.setTempoEstimadoMin(doBairro != null ? doBairro : delivery.tempoEntregaMin());
            }
        }
        BigDecimal desconto = ofertaService.combos(carrinho.getLojaId(), carrinho.getItens()).desconto();
        var aplicado = cupomService.aplicar(carrinho.getLojaId(), request.cupom(), subtotal, subtotalPorCategoria, subtotalPorProduto, frete);
        if (aplicado.isPresent()) {
            var resgate = aplicado.get();
            desconto = desconto.add(resgate.desconto()).min(subtotal);
            pedido.setCupomCodigo(resgate.codigo());
            if (resgate.freteGratis()) {
                frete = BigDecimal.ZERO.setScale(2);
                pedido.setValorFrete(frete);
            }
        }
        // Cupom só de frete grátis grava desconto zero, não vazio.
        if (desconto.signum() > 0 || aplicado.isPresent()) {
            pedido.setValorDesconto(desconto);
        }
        pedido.setValorTotal(subtotal.subtract(desconto).add(frete));
        BigDecimal saldo = BigDecimal.ZERO;
        if (Boolean.TRUE.equals(request.usarSaldo())) {
            saldo = fidelidade.reservar(carrinho.getLojaId(), cliente, sessao, subtotal.subtract(desconto).max(BigDecimal.ZERO),
                    pedido.getValorTotal());
            if (saldo.signum() > 0) {
                pedido.setSaldoUsado(saldo);
                pedido.setValorDesconto(desconto.add(saldo));
                pedido.setValorTotal(pedido.getValorTotal().subtract(saldo));
            }
        }

        if (request.formaPagamento() == br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja.DINHEIRO
                && request.trocoPara() != null) {
            if (request.trocoPara().compareTo(pedido.getValorTotal()) < 0) {
                throw new BusinessException(LojaVirtualErrorCode.TROCO_MENOR_QUE_TOTAL);
            }
            pedido.setTrocoPara(request.trocoPara());
        }

        Pedido pedidoSalvo = pedidoRepository.save(pedido);
        if (saldo.signum() > 0) {
            fidelidade.debitar(pedidoSalvo, saldo);
        }
        if (request.codigoIndicacao() != null && !request.codigoIndicacao().isBlank()) {
            fidelidade.indicar(pedidoSalvo, request.codigoIndicacao());
        }
        notificacaoService.registrar(pedidoSalvo, br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_CRIADO);
        carrinho.setSituacao(SituacaoCarrinho.FINALIZADO);
        if (request.formaPagamento().naEntrega()) {
            pedidoService.liberarNaEntrega(pedidoSalvo);
        }
        return mapper.toResponse(pedidoSalvo);
    }

    private void exigirAberto(Carrinho carrinho) {
        if (carrinho.getSituacao() != SituacaoCarrinho.ABERTO) {
            throw new ConflictException(LojaVirtualErrorCode.CARRINHO_JA_FINALIZADO);
        }
    }

    private ItemCarrinho buscarItem(Carrinho carrinho, Long itemId) {
        return carrinho.getItens().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Item do carrinho", itemId));
    }

    /** Registra o e-mail de contato (usado só no lembrete de carrinho abandonado). */
    @Transactional
    public void informarContato(String token, String email) {
        Carrinho carrinho = buscarEntidade(token);
        if (carrinho.getSituacao() != SituacaoCarrinho.ABERTO) {
            throw new br.com.cactusdigital.erp.common.exception.ConflictException(
                    br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode.CARRINHO_JA_FINALIZADO);
        }
        String novo = email.trim().toLowerCase();
        if (carrinho.getLembreteToken() == null || !novo.equals(carrinho.getEmail())) {
            // e-mail trocado: o link que o anterior eventualmente recebeu deixa de valer
            carrinho.setLembreteToken(UUID.randomUUID().toString());
        }
        carrinho.setEmail(novo);
        carrinho.setLembreteConsentimentoEm(java.time.Instant.now());
    }

    /**
     * Link do e-mail: reabre o carrinho abandonado reservando de novo o que ainda houver em estoque; o que acabou
     * sai do carrinho. Repetir o clique devolve o mesmo carrinho.
     */
    @Transactional
    public CarrinhoResponse recuperar(String lembreteToken) {
        Carrinho carrinho = doLembrete(lembreteToken);
        if (carrinho.getSituacao() == SituacaoCarrinho.FINALIZADO) {
            throw new ConflictException(LojaVirtualErrorCode.CARRINHO_JA_FINALIZADO);
        }
        if (carrinho.getSituacao() == SituacaoCarrinho.ABANDONADO) {
            for (var i = carrinho.getItens().iterator(); i.hasNext();) {
                ItemCarrinho item = i.next();
                if (!varianteService.tentarReservar(item.getVarianteProdutoLoja().getId(), item.getQuantidade())) {
                    i.remove();
                    itemRepository.delete(item);
                }
            }
            carrinho.setSituacao(SituacaoCarrinho.ABERTO);
        }
        return buscarPorToken(carrinho.getToken());
    }

    /** Pedido de não receber mais lembretes desta loja (LGPD). Guarda só o hash do e-mail. */
    @Transactional
    public void descadastrarLembretes(String lembreteToken) {
        Carrinho carrinho = doLembrete(lembreteToken);
        if (carrinho.getEmail() == null) {
            return;
        }
        repository.descadastrar(carrinho.getLojaId(), carrinho.getEmail());
        repository.cancelarLembretesPendentes(carrinho.getLojaId(), carrinho.getEmail());
    }

    private Carrinho doLembrete(String lembreteToken) {
        return repository.findByLembreteToken(lembreteToken)
                .orElseThrow(() -> NotFoundException.of("Carrinho", "do link"));
    }

    /** Comprador logado no app: liga o carrinho ao e-mail dele (lembretes de abandono). */
    @Transactional
    public void vincularComprador(String token, String sessao) {
        Carrinho carrinho = buscarEntidade(token);
        contaCliente.clienteDaSessao(carrinho.getLojaId(), sessao)
                .flatMap(clienteLojaRepository::findById)
                .ifPresent(c -> {
                    String email = c.getEmail().trim().toLowerCase();
                    if (!email.equals(carrinho.getEmail())) {
                        // estar logado não é consentimento para e-mail de lembrete
                        carrinho.setLembreteConsentimentoEm(null);
                        carrinho.setLembreteToken(null);
                    }
                    carrinho.setEmail(email);
                });
    }

    private Carrinho buscarEntidade(String token) {
        return repository.findByToken(token).orElseThrow(() -> NotFoundException.of("Carrinho", token));
    }
}
