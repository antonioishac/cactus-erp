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
 * só aí o dinheiro volta. A nota fiscal de devolução não é emitida aqui.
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
        Map<Long, BigDecimal> parcial = itensDeParcial(pedido, itens);
        Devolucao devolucao = repository.save(Devolucao.builder()
                .pedidoId(pedidoId)
                .lojaId(pedido.getLojaId())
                .situacao(SituacaoDevolucao.SOLICITADA)
                .motivo(motivo.trim())
                .build());
        parcial.forEach((itemId, quantidade) -> itemRepository.save(DevolucaoItem.builder()
                .devolucaoId(devolucao.getId())
                .itemPedidoId(itemId)
                .quantidade(quantidade)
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
        return decidir(d, SituacaoDevolucao.APROVADA, resposta, EventoNotificacao.DEVOLUCAO_APROVADA);
    }

    @Transactional
    public DevolucaoResponse recusar(Long id, String resposta) {
        if (resposta == null || resposta.isBlank()) {
            throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_SEM_JUSTIFICATIVA);
        }
        Devolucao d = travar(id, SituacaoDevolucao.SOLICITADA);
        return decidir(d, SituacaoDevolucao.RECUSADA, resposta, EventoNotificacao.DEVOLUCAO_RECUSADA);
    }

    /** Mercadoria recebida: reembolsa (falha do gateway desfaz tudo), repõe o estoque e encerra o pedido. */
    public DevolucaoResponse concluir(Long id, boolean reporEstoque, FormaReembolso forma) {
        return reembolsoGateway.executar(() -> concluirNaTransacao(id, reporEstoque, forma));
    }

    private DevolucaoResponse concluirNaTransacao(Long id, boolean reporEstoque, FormaReembolso forma) {
        Devolucao d = travar(id, SituacaoDevolucao.APROVADA);
        Pedido pedido = travarPedido(d.getPedidoId());
        d.setFormaReembolso(forma == null ? FormaReembolso.DINHEIRO : forma);
        Map<Long, BigDecimal> parcial = quantidades(d.getId());
        if (parcial.isEmpty()) {
            concluirPedidoInteiro(d, pedido, reporEstoque);
        } else {
            concluirParcial(d, pedido, parcial, reporEstoque);
        }
        d.setSituacao(SituacaoDevolucao.CONCLUIDA);
        String aviso = null;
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
        boolean tudo = escolhido.size() == comprado.size()
                && escolhido.entrySet().stream().allMatch(e -> e.getValue().compareTo(comprado.get(e.getKey())) == 0);
        return tudo ? Map.of() : escolhido;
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
        List<DevolucaoResponse.Item> itens = p.getItens().stream()
                .filter(i -> parcial.containsKey(i.getId()))
                .map(i -> new DevolucaoResponse.Item(i.getNomeSnapshot(), parcial.get(i.getId())))
                .toList();
        return new DevolucaoResponse(d.getId(), p.getId(), d.getLojaId(), p.getClienteLoja().getNome(), p.getValorTotal(),
                d.getSituacao(), d.getMotivo(), d.getResposta(), d.getValorReembolsado(), d.getDataCriacao(),
                parcial.isEmpty() ? p.getValorTotal() : valorDaDevolucao(p, parcial), itens, d.getFormaReembolso(), d.getCodigoVale());
    }
}
