package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.DevolucaoResponse;
import br.com.cactusdigital.erp.loja.entity.Devolucao;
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
    private final PedidoRepository pedidoRepository;
    private final EscopoLoja escopo;
    private final VarianteProdutoLojaService varianteService;
    private final ReembolsoPagamentoService reembolsoService;
    private final NotificacaoPedidoService notificacaoService;
    private final IntegracaoEstoqueService integracaoEstoque;
    private final IntegracaoFinanceiraService integracaoFinanceira;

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
    void solicitar(Long pedidoId, String motivo) {
        Pedido pedido = travarPedido(pedidoId);
        if (repository.existsByPedidoId(pedidoId) || !podeDevolver(pedido)) {
            throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_NAO_PERMITIDA);
        }
        repository.save(Devolucao.builder()
                .pedidoId(pedidoId)
                .lojaId(pedido.getLojaId())
                .situacao(SituacaoDevolucao.SOLICITADA)
                .motivo(motivo.trim())
                .build());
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
    @Transactional
    public DevolucaoResponse concluir(Long id, boolean reporEstoque) {
        Devolucao d = travar(id, SituacaoDevolucao.APROVADA);
        Pedido pedido = travarPedido(d.getPedidoId());
        d.setValorReembolsado(reembolsoService.reembolsarPedido(pedido.getId()));
        if (reporEstoque) {
            for (ItemPedido item : pedido.getItens()) {
                varianteService.devolverEstoque(item.getVarianteProdutoLojaId(), item.getQuantidade());
            }
            integracaoEstoque.registrarEstorno(pedido);
        }
        integracaoFinanceira.registrarCancelamento(pedido);
        pedido.setSituacao(SituacaoPedido.DEVOLVIDO);
        d.setSituacao(SituacaoDevolucao.CONCLUIDA);
        notificacaoService.registrar(pedido, EventoNotificacao.DEVOLUCAO_CONCLUIDA);
        return paraResposta(d);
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
        return new DevolucaoResponse(d.getId(), p.getId(), d.getLojaId(), p.getClienteLoja().getNome(), p.getValorTotal(),
                d.getSituacao(), d.getMotivo(), d.getResposta(), d.getValorReembolsado(), d.getDataCriacao());
    }
}
