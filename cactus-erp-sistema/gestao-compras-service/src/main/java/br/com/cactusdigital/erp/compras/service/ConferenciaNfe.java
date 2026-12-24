package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResponse;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeItem;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Cálculos da conferência: conversão de unidade, custo de entrada e divergências contra o pedido. */
@Component
@RequiredArgsConstructor
public class ConferenciaNfe {

    private static final BigDecimal TOLERANCIA_PRECO = new BigDecimal("0.01");

    private final PedidoCompraRepository pedidoRepository;
    private final RecebimentoCompraRepository recebimentoRepository;

    static BigDecimal quantidadeEstoque(ImportacaoNfeItem item) {
        return item.getQuantidade().multiply(item.getFatorConversao()).setScale(6, RoundingMode.HALF_UP);
    }

    /** Produto - desconto + frete + seguro + outras + II, mais IPI e ST quando não recuperáveis. */
    static BigDecimal custoUnitario(ImportacaoNfeItem item, boolean comIpi, boolean comSt) {
        BigDecimal custo = item.getValorProduto().subtract(item.getValorDesconto()).add(item.getValorFrete())
                .add(item.getValorSeguro()).add(item.getValorOutras()).add(item.getValorIi());
        if (comIpi) {
            custo = custo.add(item.getValorIpi());
        }
        if (comSt) {
            custo = custo.add(item.getValorSt());
        }
        return custo.max(BigDecimal.ZERO).divide(quantidadeEstoque(item), 6, RoundingMode.HALF_UP);
    }

    static BigDecimal precoLiquido(ImportacaoNfeItem item) {
        return item.getValorProduto().subtract(item.getValorDesconto())
                .divide(quantidadeEstoque(item), 6, RoundingMode.HALF_UP);
    }

    /** Um pedido é recebido ou pelo XML ou digitando: misturar geraria contas a pagar em dobro. */
    void exigirCompativel(ImportacaoNfe importacao, PedidoCompra pedido) {
        String motivo = null;
        if (!pedido.getEmpresaId().equals(importacao.getEmpresaId())) {
            motivo = "O pedido é de outra empresa";
        } else if (!pedido.getFornecedorId().equals(importacao.getFornecedorId())) {
            motivo = "O pedido é de outro fornecedor";
        } else if (pedido.getSituacao() != SituacaoPedidoCompra.ENVIADO
                && pedido.getSituacao() != SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO) {
            motivo = "O pedido não está aguardando recebimento";
        } else if (recebimentoRepository.contarManuais(pedido.getId()) > 0) {
            motivo = "O pedido já teve recebimento digitado; continue por ele";
        }
        if (motivo != null) {
            throw new BusinessException(ComprasErrorCode.NFE_PEDIDO_INCOMPATIVEL, motivo);
        }
    }

    List<ImportacaoNfeResponse.Divergencia> divergencias(ImportacaoNfe importacao) {
        List<ImportacaoNfeResponse.Divergencia> lista = new ArrayList<>();
        if (importacao.getPedidoId() == null || importacao.getSituacao() != SituacaoImportacaoNfe.PENDENTE) {
            return lista;
        }
        PedidoCompra pedido = pedidoRepository.findById(importacao.getPedidoId()).orElseThrow();
        for (ImportacaoNfeItem item : importacao.getItens()) {
            if (item.getProdutoId() == null) {
                continue;
            }
            List<PedidoCompraItem> doProduto = pedido.getItens().stream()
                    .filter(p -> p.getProdutoId().equals(item.getProdutoId())).toList();
            if (doProduto.isEmpty()) {
                lista.add(new ImportacaoNfeResponse.Divergencia("ITEM_FORA_DO_PEDIDO", item.getId(),
                        "Produto não está no pedido", null, quantidadeEstoque(item)));
                continue;
            }
            BigDecimal pendente = doProduto.stream()
                    .map(p -> p.getQuantidadePendente().multiply(p.getFatorConversaoEstoque()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            // a mesma mercadoria pode vir em mais de um item da nota (um por lote, por exemplo)
            BigDecimal naNota = importacao.getItens().stream()
                    .filter(i -> item.getProdutoId().equals(i.getProdutoId()))
                    .map(ConferenciaNfe::quantidadeEstoque)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (naNota.compareTo(pendente) != 0) {
                lista.add(new ImportacaoNfeResponse.Divergencia("QUANTIDADE", item.getId(),
                        "Quantidade da nota diferente do saldo do pedido", pendente, naNota));
            }
            PedidoCompraItem pedidoItem = doProduto.getFirst();
            BigDecimal precoPedido = pedidoItem.getValorTotal().divide(
                    pedidoItem.getQuantidade().multiply(pedidoItem.getFatorConversaoEstoque()), 6, RoundingMode.HALF_UP);
            BigDecimal precoNota = precoLiquido(item);
            if (precoNota.subtract(precoPedido).abs().compareTo(TOLERANCIA_PRECO) > 0) {
                lista.add(new ImportacaoNfeResponse.Divergencia("PRECO", item.getId(),
                        "Preço unitário diferente do pedido", precoPedido, precoNota));
            }
        }
        return lista;
    }

    ImportacaoNfeResponse montar(ImportacaoNfe i) {
        boolean confirmada = i.getSituacao() == SituacaoImportacaoNfe.CONFIRMADA;
        var itens = i.getItens().stream().map(x -> new ImportacaoNfeResponse.Item(x.getId(), x.getNumeroItem(),
                x.getCodigoFornecedor(), x.getGtin(), x.getDescricao(), x.getNcm(), x.getCest(), x.getCfop(),
                x.getUnidade(), x.getQuantidade(), x.getValorUnitario(), x.getValorProduto(), x.getValorDesconto(),
                x.getValorFrete(), x.getValorSeguro(), x.getValorOutras(), x.getValorIpi(), x.getValorSt(),
                x.getProdutoId(), x.getFatorConversao(), x.getVinculo(), x.getDepositoId(),
                confirmada ? x.getQuantidadeEstoque() : quantidadeEstoque(x),
                confirmada ? x.getCustoUnitario() : custoUnitario(x, true, true),
                x.getLotes().stream().map(l -> new ImportacaoNfeResponse.Lote(l.getCodigo(), l.getQuantidade(),
                        l.getDataFabricacao(), l.getDataValidade())).toList())).toList();
        return new ImportacaoNfeResponse(i.getId(), i.getEmpresaId(), i.getChaveAcesso(), i.getNumero(), i.getSerie(),
                i.getAmbiente(), i.getDataEmissao(), i.getSituacao(), i.getOrigem(), i.getDfeDocumentoId(),
                new ImportacaoNfeResponse.Emitente(i.getEmitCnpj(), i.getEmitNome(), i.getEmitFantasia(), i.getEmitIe(),
                        i.getEmitLogradouro(), i.getEmitNumero(), i.getEmitBairro(), i.getEmitMunicipio(),
                        i.getEmitCodigoIbge(), i.getEmitUf(), i.getEmitCep(), i.getEmitFone()),
                i.getFornecedorId(), i.getPedidoId(), i.getValorProdutos(), i.getValorTotal(), i.getDataConfirmacao(),
                itens,
                i.getDuplicatas().stream().map(d -> new ImportacaoNfeResponse.Duplicata(d.getNumero(),
                        d.getDataVencimento(), d.getValor())).toList(),
                divergencias(i));
    }
}
