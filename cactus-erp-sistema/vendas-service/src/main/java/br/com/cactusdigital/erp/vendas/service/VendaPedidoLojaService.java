package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.dto.VendaPedidoLojaRequest;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.vendas.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import br.com.cactusdigital.erp.vendas.dto.AjusteVendaPedidoLojaRequest;
import br.com.cactusdigital.erp.vendas.entity.SituacaoComissao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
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
    private final br.com.cactusdigital.erp.vendas.repository.VendaComissaoRepository comissaoRepository;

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
        for (VendaPedidoLojaRequest.Item item : request.itens()) {
            BigDecimal valor = item.quantidade().multiply(item.valorUnitario());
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
        totalizar(venda, request.valorTotal());
        venda = repository.save(venda);
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(venda.getEmpresaId(), "VENDA_FATURADA",
                venda.getId(), venda.getValorTotal(), venda.getDataVenda(), "Venda #" + venda.getId()));
        return venda.getId();
    }

    /**
     * Devolução parcial: a venda passa a ter só os itens e o valor que restaram; a comissão pendente acompanha na
     * mesma proporção. Sem venda ou já cancelada: não faz nada. Na contabilidade sai um estorno parcial
     * (idempotente pelo valor final, por isso é reenviado mesmo sem mudança aqui).
     */
    @Transactional
    public void ajustar(Long pedidoId, AjusteVendaPedidoLojaRequest request) {
        VendaCabecalho venda = repository.findByPedidoLojaId(pedidoId)
                .filter(v -> v.getSituacao() == SituacaoVenda.CONFIRMADA)
                .orElse(null);
        if (venda == null) {
            return;
        }
        var restantes = new ArrayList<>(request.itens());
        for (var linhas = venda.getItens().iterator(); linhas.hasNext(); ) {
            VendaItem linha = linhas.next();
            BigDecimal quantidade = BigDecimal.ZERO;
            // o mesmo produto e preço pode estar em mais de uma linha: cada uma leva no máximo o que já tinha
            for (int i = 0; i < restantes.size(); i++) {
                var r = restantes.get(i);
                if (r.produtoId().equals(linha.getProdutoId())
                        && r.valorUnitario().compareTo(linha.getValorUnitario()) == 0) {
                    BigDecimal usada = r.quantidade().min(linha.getQuantidade().subtract(quantidade));
                    quantidade = quantidade.add(usada);
                    restantes.set(i, new AjusteVendaPedidoLojaRequest.Item(
                            r.produtoId(), r.quantidade().subtract(usada), r.valorUnitario()));
                }
            }
            if (quantidade.signum() == 0) {
                linhas.remove();
                continue;
            }
            BigDecimal valor = quantidade.multiply(linha.getValorUnitario());
            linha.setQuantidade(quantidade);
            linha.setValorSubtotal(valor);
            linha.setValorTotal(valor);
        }
        BigDecimal anterior = venda.getValorTotal();
        BigDecimal novo = request.valorTotal();
        totalizar(venda, novo);
        String motivo = "Devolução parcial da venda #" + venda.getId();
        eventPublisher.publishEvent(novo.signum() > 0
                ? new br.com.cactusdigital.erp.vendas.event.AjusteContabilSolicitadoEvent(
                        venda.getEmpresaId(), "VENDA_FATURADA", venda.getId(), novo, motivo)
                : new EstornoContabilSolicitadoEvent(venda.getEmpresaId(), "VENDA_FATURADA", venda.getId(), motivo));
        if (anterior.signum() > 0 && anterior.compareTo(novo) != 0) {
            venda.setValorComissao(proporcional(venda.getValorComissao(), novo, anterior));
            comissaoRepository.findByVendaId(venda.getId()).stream()
                    .filter(c -> c.getSituacao() == SituacaoComissao.PENDENTE)
                    .forEach(c -> {
                        c.setValorVenda(proporcional(c.getValorVenda(), novo, anterior));
                        c.setValorComissao(proporcional(c.getValorComissao(), novo, anterior));
                    });
        }
    }

    private static BigDecimal proporcional(BigDecimal valor, BigDecimal novo, BigDecimal anterior) {
        return valor == null ? null : valor.multiply(novo).divide(anterior, 6, RoundingMode.HALF_UP);
    }

    /** O total é o que o comprador pagou: a diferença vira desconto (cupom, saldo) ou acréscimo. */
    private static void totalizar(VendaCabecalho venda, BigDecimal total) {
        BigDecimal subtotal = venda.getItens().stream().map(VendaItem::getValorSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal diferenca = subtotal.add(venda.getValorFrete()).subtract(total);
        venda.setValorSubtotal(subtotal);
        venda.setValorDesconto(diferenca.max(BigDecimal.ZERO));
        venda.setValorSeguro(diferenca.negate().max(BigDecimal.ZERO));
        venda.setValorTotal(total);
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
