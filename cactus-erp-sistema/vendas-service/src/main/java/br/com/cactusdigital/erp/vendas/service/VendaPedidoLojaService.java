package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.dto.VendaPedidoLojaRequest;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.vendas.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra como venda confirmada o pedido pago da loja virtual. Não movimenta estoque, não gera título (a loja já
 * fez os dois), não gera comissão e não emite documento fiscal.
 */
@Service
@RequiredArgsConstructor
public class VendaPedidoLojaService {

    private final VendaCabecalhoRepository repository;
    private final VendaCondicoesPagamentoService condicoesService;
    private final NotaFiscalTipoService notaFiscalTipoService;
    private final VendedorService vendedorService;
    private final ApplicationEventPublisher eventPublisher;

    /** Repetir o mesmo pedido devolve a venda já criada. */
    @Transactional
    public Long registrar(VendaPedidoLojaRequest request) {
        var existente = repository.findByPedidoLojaId(request.pedidoId());
        if (existente.isPresent()) {
            return existente.get().getId();
        }
        VendaCabecalho venda = VendaCabecalho.builder()
                .pedidoLojaId(request.pedidoId())
                .empresaId(request.empresaId())
                .clienteId(request.clienteId())
                .vendedor(vendedorService.buscarEntidade(request.vendedorId()))
                .condicoesPagamento(condicoesService.buscarEntidade(request.condicoesPagamentoId()))
                .notaFiscalTipo(notaFiscalTipoService.buscarEntidade(request.notaFiscalTipoId()))
                .formaPagamentoId(request.formaPagamentoId())
                .dataVenda(request.dataVenda())
                .valorFrete(request.valorFrete())
                .observacao("Pedido #" + request.pedidoId() + " da loja virtual")
                .situacao(SituacaoVenda.CONFIRMADA)
                .build();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (VendaPedidoLojaRequest.Item item : request.itens()) {
            BigDecimal valor = item.quantidade().multiply(item.valorUnitario());
            subtotal = subtotal.add(valor);
            venda.getItens().add(VendaItem.builder()
                    .venda(venda)
                    .produtoId(item.produtoId())
                    .depositoId(item.depositoId())
                    .quantidade(item.quantidade())
                    .valorUnitario(item.valorUnitario())
                    .valorSubtotal(valor)
                    .valorDesconto(BigDecimal.ZERO)
                    .valorTotal(valor)
                    .build());
        }
        // o total é o que o comprador pagou: a diferença vira desconto (cupom, saldo) ou acréscimo
        BigDecimal diferenca = subtotal.add(request.valorFrete()).subtract(request.valorTotal());
        venda.setValorSubtotal(subtotal);
        venda.setValorDesconto(diferenca.max(BigDecimal.ZERO));
        venda.setValorSeguro(diferenca.negate().max(BigDecimal.ZERO));
        venda.setValorTotal(request.valorTotal());
        venda = repository.save(venda);
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(venda.getEmpresaId(), "VENDA_FATURADA",
                venda.getId(), venda.getValorTotal(), venda.getDataVenda(), "Venda #" + venda.getId()));
        return venda.getId();
    }

    /** Pedido cancelado ou devolvido por inteiro. Sem venda ou já cancelada: não faz nada. */
    @Transactional
    public void cancelar(Long pedidoId) {
        repository.findByPedidoLojaId(pedidoId)
                .filter(v -> v.getSituacao() == SituacaoVenda.CONFIRMADA)
                .ifPresent(venda -> {
                    venda.setSituacao(SituacaoVenda.CANCELADA);
                    eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(venda.getEmpresaId(),
                            "VENDA_FATURADA", venda.getId(), "Venda #" + venda.getId() + " cancelada"));
                });
    }
}
