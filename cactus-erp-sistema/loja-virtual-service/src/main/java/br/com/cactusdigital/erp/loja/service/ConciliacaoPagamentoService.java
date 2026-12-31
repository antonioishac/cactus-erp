package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.EventoPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.Resultado;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Concilia o aviso do gateway com o pagamento, o pedido e a reserva de estoque. Idempotente (evento repetido não faz
 * nada), serializado por {@code FOR UPDATE} no pagamento e respeitando a máquina de estados.
 * <ul>
 *   <li>aprovado com o pedido aguardando → paga o pedido (baixa a reserva de estoque);</li>
 *   <li>aprovado com o pedido já cancelado/enviado (PIX pago depois de expirar, p.ex.) → reembolsa;</li>
 *   <li>recusado → o pagamento é encerrado e o comprador pode tentar de novo.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConciliacaoPagamentoService {

    @org.springframework.beans.factory.annotation.Autowired
    private PushService pushService;

    private final PagamentoPedidoRepository pagamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final PedidoService pedidoService;
    private final ReembolsoPagamentoService reembolsoService;
    private final ReembolsoGateway reembolsoGateway;

    /** Resultado aplicado: {@code false} quando o evento não mudou nada (repetido ou fora de ordem). */
    public boolean aplicar(String gateway, EventoPagamento evento) {
        return reembolsoGateway.executar(() -> aplicarNaTransacao(gateway, evento));
    }

    private boolean aplicarNaTransacao(String gateway, EventoPagamento evento) {
        PagamentoPedido pagamento = pagamentoRepository.buscarParaAtualizar(gateway, evento.referenciaExterna())
                .orElseThrow(() -> NotFoundException.of("Pagamento", evento.referenciaExterna()));
        SituacaoPagamento atual = pagamento.getSituacao();
        if (evento.resultado() == Resultado.RECUSADO) {
            if (atual == SituacaoPagamento.PENDENTE || atual == SituacaoPagamento.EM_ANALISE) {
                pagamento.setMotivoRecusa("Recusado pelo provedor de pagamento");
                pagamento.transitar(SituacaoPagamento.RECUSADO);
                pushService.pagamento(pagamento);
                return true;
            }
            return false;
        }
        if (!atual.podeIrPara(SituacaoPagamento.APROVADO)) {
            return false; // já aprovado/reembolsado/recusado: webhook repetido ou tardio
        }
        pagamento.transitar(SituacaoPagamento.APROVADO);
        Pedido pedido = pedidoRepository.buscarParaAtualizar(pagamento.getPedidoId()).orElseThrow();
        if (pedido.getSituacao() == SituacaoPedido.AGUARDANDO_PAGAMENTO) {
            pedidoService.confirmarPagamento(pedido.getId());
        } else {
            log.warn("Pagamento {} aprovado com o pedido {} já {} — reembolsando", pagamento.getId(), pedido.getId(),
                    pedido.getSituacao());
            reembolsoService.reembolsar(pagamento);
        }
        return true;
    }
}
