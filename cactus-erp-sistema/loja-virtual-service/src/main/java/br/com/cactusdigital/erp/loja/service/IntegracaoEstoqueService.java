package br.com.cactusdigital.erp.loja.service;

import java.util.stream.Collectors;
import java.util.Map;
import java.math.BigDecimal;
import br.com.cactusdigital.erp.loja.entity.DevolucaoItem;
import br.com.cactusdigital.erp.loja.entity.IntegracaoEstoque;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoEstoque;
import br.com.cactusdigital.erp.loja.repository.IntegracaoEstoqueRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava, na mesma transação da venda, o que precisa ser lançado no ERP ({@link ErpSincronizacaoService} envia
 * depois): o ERP fora do ar nunca impede confirmar um pagamento.
 */
@Service
@RequiredArgsConstructor
public class IntegracaoEstoqueService {

    private final IntegracaoEstoqueRepository repository;
    private final LojaRepository lojaRepository;
    private final VarianteProdutoLojaRepository varianteRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarVenda(Pedido pedido) {
        Long deposito = lojaRepository.findById(pedido.getLojaId()).map(l -> l.getDepositoErpId()).orElse(null);
        if (deposito == null) {
            return;
        }
        for (ItemPedido item : pedido.getItens()) {
            Long produtoErp = varianteRepository.findById(item.getVarianteProdutoLojaId())
                    .map(v -> v.getProdutoErpId()).orElse(null);
            if (produtoErp != null) {
                salvar(pedido, item, produtoErp, deposito, TipoIntegracaoEstoque.SAIDA, item.getQuantidade());
            }
        }
    }

    /** A mercadoria voltou ao estoque (cancelamento ou devolução). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarEstorno(Pedido pedido) {
        registrarEstorno(pedido, pedido.getItens().stream()
                .collect(Collectors.toMap(ItemPedido::getId, ItemPedido::getQuantidade)));
    }

    /** Estorna só as quantidades informadas (devolução parcial). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarEstorno(Pedido pedido, Map<Long, BigDecimal> quantidades) {
        for (ItemPedido item : pedido.getItens()) {
            BigDecimal quantidade = quantidades.get(item.getId());
            if (quantidade == null) {
                continue;
            }
            repository.findByItemPedidoIdAndTipo(item.getId(), TipoIntegracaoEstoque.SAIDA).ifPresent(saida -> {
                boolean certamenteNaoLancada = saida.getSituacao() == SituacaoIntegracao.REJEITADO
                        || (saida.getSituacao() == SituacaoIntegracao.PENDENTE && saida.getTentativas() == 0);
                if (!certamenteNaoLancada) {
                    salvar(pedido, item, saida.getProdutoErpId(), saida.getDepositoErpId(), TipoIntegracaoEstoque.ENTRADA,
                            quantidade);
                } else if (saida.getQuantidade().compareTo(quantidade) > 0) {
                    saida.setQuantidade(saida.getQuantidade().subtract(quantidade));
                } else {
                    repository.delete(saida);
                }
            });
        }
    }

    /**
     * Saída do produto que vai no lugar do devolvido. A referência é o item da devolução com sinal negativo: o ERP
     * ignora repetição por origem, e o id positivo já é o da venda do item do pedido.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarTroca(Pedido pedido, DevolucaoItem troca, Long produtoErp) {
        Long deposito = lojaRepository.findById(pedido.getLojaId()).map(l -> l.getDepositoErpId()).orElse(null);
        if (deposito == null || produtoErp == null) {
            return;
        }
        repository.save(IntegracaoEstoque.builder()
                .lojaId(pedido.getLojaId())
                .pedidoId(pedido.getId())
                .itemPedidoId(-troca.getId())
                .varianteId(troca.getVarianteTrocaId())
                .produtoErpId(produtoErp)
                .depositoErpId(deposito)
                .tipo(TipoIntegracaoEstoque.SAIDA)
                .quantidade(troca.getQuantidade())
                .situacao(SituacaoIntegracao.PENDENTE)
                .build());
    }

    private void salvar(Pedido pedido, ItemPedido item, Long produtoErp, Long deposito, TipoIntegracaoEstoque tipo,
            BigDecimal quantidade) {
        repository.save(IntegracaoEstoque.builder()
                .lojaId(pedido.getLojaId())
                .pedidoId(pedido.getId())
                .itemPedidoId(item.getId())
                .varianteId(item.getVarianteProdutoLojaId())
                .produtoErpId(produtoErp)
                .depositoErpId(deposito)
                .tipo(tipo)
                .quantidade(quantidade)
                .situacao(SituacaoIntegracao.PENDENTE)
                .build());
    }
}
