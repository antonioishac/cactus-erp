package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Operações do lojista/staff sobre pagamentos: consultar por pedido, decidir análise do antifraude e reembolsar. */
@Service
@RequiredArgsConstructor
public class PagamentoGestaoService {

    @org.springframework.beans.factory.annotation.Autowired
    private PushService pushService;

    private final PagamentoPedidoRepository pagamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final PedidoService pedidoService;
    private final ReembolsoPagamentoService reembolsoService;
    private final ReembolsoGateway reembolsoGateway;
    private final PagamentoAssembler assembler;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<PagamentoResponse> doPedido(Long pedidoId) {
        Pedido pedido = pedido(pedidoId);
        return pagamentoRepository.findByPedidoIdOrderByIdAsc(pedidoId).stream()
                .map(p -> assembler.montar(p, pedido.getSituacao(), null)).toList();
    }

    public PagamentoResponse reembolsar(Long pagamentoId, BigDecimal valor, BigDecimal jaReembolsado) {
        return reembolsoGateway.executar(() -> reembolsarNaTransacao(pagamentoId, valor, jaReembolsado));
    }

    private PagamentoResponse reembolsarNaTransacao(Long pagamentoId, BigDecimal valor, BigDecimal jaReembolsado) {
        PagamentoPedido p = pagamentoRepository.findById(pagamentoId).orElseThrow(() -> NotFoundException.of("Pagamento", pagamentoId));
        Pedido pedido = pedido(p.getPedidoId());
        PagamentoPedido atualizado = reembolsoService.reembolsarPagamento(pagamentoId, valor, jaReembolsado);
        return assembler.montar(atualizado, pedido.getSituacao(), null);
    }

    /** Aprova (paga o pedido) ou recusa (devolve o valor ao comprador) um pagamento retido pelo antifraude. */
    public PagamentoResponse decidirAnalise(Long pagamentoId, boolean aprovar, String motivo) {
        return reembolsoGateway.executar(() -> decidirNaTransacao(pagamentoId, aprovar, motivo));
    }

    private PagamentoResponse decidirNaTransacao(Long pagamentoId, boolean aprovar, String motivo) {
        PagamentoPedido p = pagamentoRepository.buscarParaAtualizarPorId(pagamentoId)
                .orElseThrow(() -> NotFoundException.of("Pagamento", pagamentoId));
        Pedido pedido = pedido(p.getPedidoId());
        if (p.getSituacao() != SituacaoPagamento.EM_ANALISE) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ESTADO_INVALIDO);
        }
        if (aprovar) {
            reembolsoGateway.exigirSemReembolsoEmCurso(p.getPedidoId());
            p.transitar(SituacaoPagamento.APROVADO);
            Pedido travado = pedidoRepository.buscarParaAtualizar(pedido.getId()).orElseThrow();
            if (travado.getSituacao() == SituacaoPedido.AGUARDANDO_PAGAMENTO) {
                pedidoService.confirmarPagamento(travado.getId());
            } else {
                reembolsoService.reembolsar(p);
            }
        } else {
            reembolsoService.estornarAutorizacao(p);
            p.setMotivoRecusa(motivo == null || motivo.isBlank() ? "Recusado na análise de risco" : motivo);
            p.transitar(SituacaoPagamento.RECUSADO);
            pushService.pagamento(p);
        }
        return assembler.montar(p, pedido.getSituacao(), null);
    }

    private Pedido pedido(Long id) {
        Pedido pedido = pedidoRepository.findById(id).orElseThrow(() -> NotFoundException.of("Pedido", id));
        escopo.exigir(pedido.getLojaId());
        return pedido;
    }
}
