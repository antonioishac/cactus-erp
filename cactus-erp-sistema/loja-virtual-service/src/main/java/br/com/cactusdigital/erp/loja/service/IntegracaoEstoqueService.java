package br.com.cactusdigital.erp.loja.service;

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
                salvar(pedido, item, produtoErp, deposito, TipoIntegracaoEstoque.SAIDA);
            }
        }
    }

    /** A mercadoria voltou ao estoque (cancelamento ou devolução). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarEstorno(Pedido pedido) {
        for (ItemPedido item : pedido.getItens()) {
            repository.findByItemPedidoIdAndTipo(item.getId(), TipoIntegracaoEstoque.SAIDA).ifPresent(saida -> {
                boolean certamenteNaoLancada = saida.getSituacao() == SituacaoIntegracao.REJEITADO
                        || (saida.getSituacao() == SituacaoIntegracao.PENDENTE && saida.getTentativas() == 0);
                if (certamenteNaoLancada) {
                    repository.delete(saida);
                } else {
                    salvar(pedido, item, saida.getProdutoErpId(), saida.getDepositoErpId(), TipoIntegracaoEstoque.ENTRADA);
                }
            });
        }
    }

    private void salvar(Pedido pedido, ItemPedido item, Long produtoErp, Long deposito, TipoIntegracaoEstoque tipo) {
        repository.save(IntegracaoEstoque.builder()
                .lojaId(pedido.getLojaId())
                .pedidoId(pedido.getId())
                .itemPedidoId(item.getId())
                .varianteId(item.getVarianteProdutoLojaId())
                .produtoErpId(produtoErp)
                .depositoErpId(deposito)
                .tipo(tipo)
                .quantidade(item.getQuantidade())
                .situacao(SituacaoIntegracao.PENDENTE)
                .build());
    }
}
