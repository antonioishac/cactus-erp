package br.com.cactusdigital.erp.loja.service;

import java.util.stream.Collectors;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.math.RoundingMode;
import java.math.BigDecimal;
import br.com.cactusdigital.erp.loja.repository.DevolucaoItemRepository;
import br.com.cactusdigital.erp.loja.entity.DevolucaoItem;
import br.com.cactusdigital.erp.loja.dto.ItemDevolucaoRequest;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.DevolucaoResponse;
import br.com.cactusdigital.erp.loja.entity.Devolucao;
import br.com.cactusdigital.erp.loja.entity.FormaReembolso;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.DevolucaoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Devolução do pedido inteiro. O comprador pede enquanto o pedido está a caminho ou dentro do prazo após a entrega
 * (padrão: os 7 dias do direito de arrependimento); a loja aprova ou recusa e, ao receber a mercadoria, conclui —
 * só aí o dinheiro volta (ou sai o produto trocado, ver {@link TrocaService}). A nota fiscal de devolução não é
 * emitida aqui.
 */
@Service
@RequiredArgsConstructor
public class DevolucaoService {

    private final DevolucaoRepository repository;
    private final DevolucaoItemRepository itemRepository;
    private final PedidoRepository pedidoRepository;
    private final EscopoLoja escopo;
    private final VarianteProdutoLojaService varianteService;
    private final ReembolsoPagamentoService reembolsoService;
    private final ReembolsoGateway reembolsoGateway;
    private final FidelidadeService fidelidade;
    private final NotificacaoPedidoService notificacaoService;
    private final IntegracaoEstoqueService integracaoEstoque;
    private final IntegracaoFinanceiraService integracaoFinanceira;
    private final CupomService cupomService;
    private final TrocaService trocaService;

    @Value("${cactus.loja.devolucao.prazo-dias:7}")
    private int prazoDias;

    public boolean podeDevolver(Pedido pedido) {
        if (pedido.getSituacao() == SituacaoPedido.ENVIADO) {
            return true;
        }
        return pedido.getSituacao() == SituacaoPedido.ENTREGUE && (pedido.getDataEntrega() == null
                || pedido.getDataEntrega().isAfter(Instant.now().minus(Duration.ofDays(prazoDias))));
    }

    /** Chamado pela conta do comprador, que já conferiu que o pedido é dele. */
    @Transactional
    void solicitar(Long pedidoId, String motivo, List<ItemDevolucaoRequest> itens) {
        Pedido pedido = travarPedido(pedidoId);
        if (repository.existsByPedidoId(pedidoId) || !podeDevolver(pedido)) {
            throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_NAO_PERMITIDA);
        }
        boolean troca = trocaService.ehTroca(pedido, itens);
        // na troca os itens ficam gravados mesmo quando são todos: é neles que está a variante escolhida
        Map<Long, BigDecimal> parcial = troca ? conferirItens(pedido, itens) : itensDeParcial(pedido, itens);
        Map<Long, Long> trocas = troca ? itens.stream()
                .collect(Collectors.toMap(ItemDevolucaoRequest::itemPedidoId, ItemDevolucaoRequest::varianteTrocaId))
                : Map.of();
        Devolucao devolucao = repository.save(Devolucao.builder()
                .pedidoId(pedidoId)
                .lojaId(pedido.getLojaId())
                .situacao(SituacaoDevolucao.SOLICITADA)
                .motivo(motivo.trim())
                .formaReembolso(troca ? FormaReembolso.TROCA : FormaReembolso.DINHEIRO)
                .build());
        parcial.forEach((itemId, quantidade) -> itemRepository.save(DevolucaoItem.builder()
                .devolucaoId(devolucao.getId())
                .itemPedidoId(itemId)
                .quantidade(quantidade)
                .varianteTrocaId(trocas.get(itemId))
                .build()));
        notificacaoService.registrar(pedido, EventoNotificacao.DEVOLUCAO_SOLICITADA);
    }

    @Transactional(readOnly = true)
    public Page<DevolucaoResponse> listar(Long lojaId, SituacaoDevolucao situacao, Pageable pageable) {
        return repository.filtrar(escopo.resolver(lojaId), situacao, pageable).map(this::paraResposta);
    }

    @Transactional
    public DevolucaoResponse aprovar(Long id, String resposta) {
        Devolucao d = travar(id, SituacaoDevolucao.SOLICITADA);
        if (d.getFormaReembolso() == FormaReembolso.TROCA) {
            trocaService.reservar(itemRepository.findByDevolucaoId(id));
        }
        return decidir(d, SituacaoDevolucao.APROVADA, resposta, EventoNotificacao.DEVOLUCAO_APROVADA);
    }

    @Transactional
    public DevolucaoResponse recusar(Long id, String resposta) {
        if (resposta == null || resposta.isBlank()) {
            throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_SEM_JUSTIFICATIVA);
        }
        Devolucao d = repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Devolução", id));
        escopo.exigir(d.getLojaId());
        // uma troca aprovada segura estoque: dá para recusar se a mercadoria não vier ou vier sem condição
        boolean trocaAprovada = d.getSituacao() == SituacaoDevolucao.APROVADA && d.getFormaReembolso() == FormaReembolso.TROCA;
        if (d.getSituacao() != SituacaoDevolucao.SOLICITADA && !trocaAprovada) {
            throw new ConflictException(LojaVirtualErrorCode.DEVOLUCAO_SITUACAO_INVALIDA);
        }
        if (trocaAprovada) {
            trocaService.liberar(itemRepository.findByDevolucaoId(id));
        }
        return decidir(d, SituacaoDevolucao.RECUSADA, resposta, EventoNotificacao.DEVOLUCAO_RECUSADA);
    }

    /** Mercadoria recebida: reembolsa (falha do gateway desfaz tudo), repõe o estoque e encerra o pedido. */
    public DevolucaoResponse concluir(Long id, boolean reporEstoque, FormaReembolso forma, String rastreioTroca) {
        return reembolsoGateway.executar(() -> concluirNaTransacao(id, reporEstoque, forma, rastreioTroca));
    }

    private DevolucaoResponse concluirNaTransacao(Long id, boolean reporEstoque, FormaReembolso forma,
            String rastreioTroca) {
        Devolucao d = travar(id, SituacaoDevolucao.APROVADA);
        Pedido pedido = travarPedido(d.getPedidoId());
        boolean pediuTroca = d.getFormaReembolso() == FormaReembolso.TROCA;
        FormaReembolso escolhida = forma != null ? forma : pediuTroca ? FormaReembolso.TROCA : FormaReembolso.DINHEIRO;
        if (escolhida == FormaReembolso.TROCA && !pediuTroca) {
            throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_TROCA_INVALIDA);
        }
        d.setFormaReembolso(escolhida);
        List<DevolucaoItem> itens = itemRepository.findByDevolucaoId(id);
        String aviso = null;
        if (escolhida == FormaReembolso.TROCA) {
            trocaService.efetivar(pedido, itens, reporEstoque);
            d.setValorReembolsado(BigDecimal.ZERO);
            d.setCodigoRastreioTroca(rastreioTroca == null || rastreioTroca.isBlank() ? null : rastreioTroca.trim());
            aviso = "Recebemos o produto e vamos enviar o novo."
                    + (d.getCodigoRastreioTroca() == null ? "" : " Rastreio: " + d.getCodigoRastreioTroca() + ".");
        } else {
            // a loja trocou o combinado por dinheiro ou vale: solta a variante que estava reservada
            if (pediuTroca) {
                trocaService.liberar(itens);
            }
            Map<Long, BigDecimal> parcial = quantidades(id);
            if (parcial.isEmpty() || cobreTudo(pedido, parcial)) {
                concluirPedidoInteiro(d, pedido, reporEstoque);
            } else {
                concluirParcial(d, pedido, parcial, reporEstoque);
            }
        }
        d.setSituacao(SituacaoDevolucao.CONCLUIDA);
        if (d.getFormaReembolso() == FormaReembolso.VALE_TROCA && d.getValorReembolsado().signum() > 0) {
            d.setCodigoVale(cupomService.criarVale(d.getLojaId(), d.getValorReembolsado()));
            aviso = "Em vez do estorno, você recebeu um vale-troca de " + br.com.cactusdigital.erp.common.text.Moeda.reais(d.getValorReembolsado())
                    + ". Use o código " + d.getCodigoVale() + " na sua próxima compra (uso único, vale por 90 dias).";
        }
        notificacaoService.registrar(pedido, EventoNotificacao.DEVOLUCAO_CONCLUIDA, aviso);
        return paraResposta(d);
    }

    /** Dinheiro de volta pelo gateway ou, no vale-troca, o mesmo valor convertido em crédito. */
    private BigDecimal devolverValor(Devolucao d, Pedido pedido, BigDecimal valorParcial) {
        if (d.getFormaReembolso() == FormaReembolso.VALE_TROCA) {
            return reembolsoService.converterEmCredito(pedido.getId(), valorParcial);
        }
        return valorParcial == null ? reembolsoService.reembolsarPedido(pedido.getId())
                : reembolsoService.reembolsarValor(pedido.getId(), valorParcial);
    }

    private void concluirPedidoInteiro(Devolucao d, Pedido pedido, boolean reporEstoque) {
        d.setValorReembolsado(devolverValor(d, pedido, null));
        if (reporEstoque) {
            for (ItemPedido item : pedido.getItens()) {
                varianteService.devolverEstoque(item.getVarianteProdutoLojaId(), item.getQuantidade());
            }
            integracaoEstoque.registrarEstorno(pedido);
        }
        integracaoFinanceira.registrarCancelamento(pedido);
        fidelidade.estornar(pedido, BigDecimal.ONE, "Devolução");
        pedido.setSituacao(SituacaoPedido.DEVOLVIDO);
    }

    /** Parte do pedido volta: reembolso e título proporcionais; o pedido segue com os demais itens. */
    private void concluirParcial(Devolucao d, Pedido pedido, Map<Long, BigDecimal> parcial, boolean reporEstoque) {
        BigDecimal valor = valorDaDevolucao(pedido, parcial);
        d.setValorReembolsado(devolverValor(d, pedido, valor));
        if (reporEstoque) {
            for (ItemPedido item : pedido.getItens()) {
                BigDecimal quantidade = parcial.get(item.getId());
                if (quantidade != null) {
                    varianteService.devolverEstoque(item.getVarianteProdutoLojaId(), quantidade);
                }
            }
            integracaoEstoque.registrarEstorno(pedido, parcial);
        }
        integracaoFinanceira.registrarReducao(pedido, pedido.getValorTotal().subtract(valor));
        BigDecimal devolvido = BigDecimal.ZERO;
        for (ItemPedido item : pedido.getItens()) {
            BigDecimal quantidade = parcial.get(item.getId());
            if (quantidade != null) {
                devolvido = devolvido.add(item.getValorTotal().multiply(quantidade).divide(item.getQuantidade(), 6, RoundingMode.HALF_UP));
            }
        }
        fidelidade.estornar(pedido, devolvido.divide(pedido.getValorSubtotal(), 6, RoundingMode.HALF_UP), "Devolução parcial");
    }

    /** Itens pedidos, já conferidos; mapa vazio quando é o pedido inteiro. */
    private Map<Long, BigDecimal> itensDeParcial(Pedido pedido, List<ItemDevolucaoRequest> itens) {
        if (itens == null || itens.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> escolhido = conferirItens(pedido, itens);
        return cobreTudo(pedido, escolhido) ? Map.of() : escolhido;
    }

    private boolean cobreTudo(Pedido pedido, Map<Long, BigDecimal> escolhido) {
        return escolhido.size() == pedido.getItens().size() && pedido.getItens().stream().allMatch(i ->
                escolhido.containsKey(i.getId()) && escolhido.get(i.getId()).compareTo(i.getQuantidade()) == 0);
    }

    private Map<Long, BigDecimal> conferirItens(Pedido pedido, List<ItemDevolucaoRequest> itens) {
        Map<Long, BigDecimal> comprado = pedido.getItens().stream()
                .collect(Collectors.toMap(ItemPedido::getId, ItemPedido::getQuantidade));
        Map<Long, BigDecimal> escolhido = new LinkedHashMap<>();
        for (ItemDevolucaoRequest item : itens) {
            BigDecimal maximo = comprado.get(item.itemPedidoId());
            if (maximo == null || item.quantidade().compareTo(maximo) > 0
                    || escolhido.put(item.itemPedidoId(), item.quantidade()) != null) {
                throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_ITEM_INVALIDO);
            }
        }
        return escolhido;
    }

    private Map<Long, BigDecimal> quantidades(Long devolucaoId) {
        return itemRepository.findByDevolucaoId(devolucaoId).stream()
                .collect(Collectors.toMap(DevolucaoItem::getItemPedidoId, DevolucaoItem::getQuantidade));
    }

    /** Preço dos itens devolvidos com o desconto do cupom rateado. O frete não volta em devolução parcial. */
    private BigDecimal valorDaDevolucao(Pedido pedido, Map<Long, BigDecimal> parcial) {
        BigDecimal itens = BigDecimal.ZERO;
        for (ItemPedido item : pedido.getItens()) {
            BigDecimal quantidade = parcial.get(item.getId());
            if (quantidade != null) {
                itens = itens.add(item.getValorTotal().multiply(quantidade).divide(item.getQuantidade(), 6, RoundingMode.HALF_UP));
            }
        }
        BigDecimal desconto = pedido.getValorDesconto() == null ? BigDecimal.ZERO : pedido.getValorDesconto();
        BigDecimal subtotal = pedido.getValorSubtotal();
        return itens.multiply(subtotal.subtract(desconto)).divide(subtotal, 2, RoundingMode.HALF_UP);
    }

    private DevolucaoResponse decidir(Devolucao d, SituacaoDevolucao situacao, String resposta, EventoNotificacao evento) {
        d.setSituacao(situacao);
        d.setResposta(resposta);
        notificacaoService.registrar(travarPedido(d.getPedidoId()), evento, resposta);
        return paraResposta(d);
    }

    private Devolucao travar(Long id, SituacaoDevolucao esperada) {
        Devolucao d = repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Devolução", id));
        escopo.exigir(d.getLojaId());
        if (d.getSituacao() != esperada) {
            throw new ConflictException(LojaVirtualErrorCode.DEVOLUCAO_SITUACAO_INVALIDA);
        }
        return d;
    }

    private Pedido travarPedido(Long pedidoId) {
        return pedidoRepository.buscarParaAtualizar(pedidoId).orElseThrow(() -> NotFoundException.of("Pedido", pedidoId));
    }

    private DevolucaoResponse paraResposta(Devolucao d) {
        Pedido p = pedidoRepository.findById(d.getPedidoId()).orElseThrow(() -> NotFoundException.of("Pedido", d.getPedidoId()));
        Map<Long, BigDecimal> parcial = quantidades(d.getId());
        Map<Long, String> trocas = itemRepository.findByDevolucaoId(d.getId()).stream()
                .filter(i -> i.getVarianteTrocaId() != null)
                .collect(Collectors.toMap(DevolucaoItem::getItemPedidoId, i -> trocaService.descricao(i.getVarianteTrocaId())));
        List<DevolucaoResponse.Item> itens = p.getItens().stream()
                .filter(i -> parcial.containsKey(i.getId()))
                .map(i -> new DevolucaoResponse.Item(i.getNomeSnapshot(), parcial.get(i.getId()), trocas.get(i.getId())))
                .toList();
        return new DevolucaoResponse(d.getId(), p.getId(), d.getLojaId(), p.getClienteLoja().getNome(), p.getValorTotal(),
                d.getSituacao(), d.getMotivo(), d.getResposta(), d.getValorReembolsado(), d.getDataCriacao(),
                parcial.isEmpty() ? p.getValorTotal() : valorDaDevolucao(p, parcial), itens, d.getFormaReembolso(), d.getCodigoVale(),
                d.getCodigoRastreioTroca());
    }
}
