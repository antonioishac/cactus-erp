package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.dto.ItemDevolucaoRequest;
import br.com.cactusdigital.erp.loja.dto.MeuPedidoResponse;
import br.com.cactusdigital.erp.loja.entity.DevolucaoItem;
import br.com.cactusdigital.erp.loja.entity.ItemPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.VarianteAtributoValor;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Troca por outra variante do mesmo produto (tamanho, cor), sem diferença de preço: a nova variante fica reservada na
 * aprovação e sai do estoque quando a loja recebe a original. Não há cobrança, estorno nem nota fiscal aqui.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TrocaService {

    private final VarianteProdutoLojaRepository repository;
    private final VarianteProdutoLojaService varianteService;
    private final IntegracaoEstoqueService integracaoEstoque;

    /** @return se o pedido do comprador é de troca; ou todos os itens trocam, ou nenhum */
    public boolean ehTroca(Pedido pedido, List<ItemDevolucaoRequest> itens) {
        if (itens == null || itens.stream().allMatch(i -> i.varianteTrocaId() == null)) {
            return false;
        }
        for (ItemDevolucaoRequest pedida : itens) {
            ItemPedido item = pedido.getItens().stream().filter(i -> i.getId().equals(pedida.itemPedidoId())).findFirst()
                    .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_ITEM_INVALIDO));
            if (opcoes(item).stream().noneMatch(v -> v.getId().equals(pedida.varianteTrocaId()))) {
                throw new BusinessException(LojaVirtualErrorCode.DEVOLUCAO_TROCA_INVALIDA);
            }
        }
        return true;
    }

    /** Só as opções com saldo para pelo menos uma unidade. */
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public List<MeuPedidoResponse.OpcaoTroca> opcoesDe(ItemPedido item) {
        return opcoes(item).stream()
                .filter(v -> v.getEstoqueDisponivel().compareTo(item.getQuantidade().min(BigDecimal.ONE)) >= 0)
                .map(v -> new MeuPedidoResponse.OpcaoTroca(v.getId(), descrever(v)))
                .toList();
    }

    public void reservar(List<DevolucaoItem> itens) {
        itens.forEach(i -> varianteService.reservar(i.getVarianteTrocaId(), i.getQuantidade()));
    }

    public void liberar(List<DevolucaoItem> itens) {
        itens.forEach(i -> varianteService.liberarReserva(i.getVarianteTrocaId(), i.getQuantidade()));
    }

    /** A original chegou: a reserva vira saída e, se couber, a original volta ao estoque. */
    public void efetivar(Pedido pedido, List<DevolucaoItem> itens, boolean reporEstoque) {
        for (DevolucaoItem troca : itens) {
            varianteService.confirmarConsumo(troca.getVarianteTrocaId(), troca.getQuantidade());
            integracaoEstoque.registrarTroca(pedido, troca,
                    repository.findById(troca.getVarianteTrocaId()).orElseThrow().getProdutoErpId());
        }
        if (!reporEstoque) {
            return;
        }
        for (DevolucaoItem troca : itens) {
            pedido.getItens().stream().filter(i -> i.getId().equals(troca.getItemPedidoId())).findFirst()
                    .ifPresent(i -> varianteService.devolverEstoque(i.getVarianteProdutoLojaId(), troca.getQuantidade()));
        }
        integracaoEstoque.registrarEstorno(pedido, itens.stream()
                .collect(Collectors.toMap(DevolucaoItem::getItemPedidoId, DevolucaoItem::getQuantidade)));
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public String descricao(Long varianteId) {
        return repository.findById(varianteId).map(TrocaService::descrever).orElse("—");
    }

    /** Outras variantes ativas do mesmo produto, com o mesmo preço de tabela da que foi comprada. */
    private List<VarianteProdutoLoja> opcoes(ItemPedido item) {
        return repository.findById(item.getVarianteProdutoLojaId())
                .filter(original -> original.getProdutoLoja().getSituacao() == Situacao.ATIVO)
                .map(original -> repository
                        .findByProdutoLoja_IdAndSituacaoOrderById(original.getProdutoLoja().getId(), Situacao.ATIVO).stream()
                        .filter(v -> !v.getId().equals(original.getId())
                                && v.getPrecoVenda().compareTo(original.getPrecoVenda()) == 0)
                        .toList())
                .orElse(List.of());
    }

    private static String descrever(VarianteProdutoLoja v) {
        String atributos = v.getValoresAtributos().stream().map(VarianteAtributoValor::getValor)
                .collect(Collectors.joining(" / "));
        return atributos.isEmpty() ? v.getSku() : atributos;
    }
}
