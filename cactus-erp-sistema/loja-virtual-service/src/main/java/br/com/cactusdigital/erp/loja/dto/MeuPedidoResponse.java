package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Pedido visto pelo próprio comprador. */
public record MeuPedidoResponse(
        Long id,
        Instant dataCriacao,
        SituacaoPedido situacao,
        BigDecimal valorTotal,
        String transportadora,
        String codigoRastreio,
        List<Item> itens,
        boolean podeDevolver,
        SituacaoDevolucao devolucao,
        String devolucaoResposta,
        String codigoVale,
        String codigoRastreioTroca,
        br.com.cactusdigital.erp.loja.entity.EtapaDelivery etapa,
        Integer tempoEstimadoMin,
        br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja formaPagamento,
        String entregador) {

    /** @param produtoId nulo quando o produto saiu do catálogo */
    public record Item(Long id, String nome, BigDecimal quantidade, BigDecimal valorTotal, Long produtoId, boolean podeAvaliar, java.util.List<br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida> opcoes, String observacao, Long varianteId,
            java.util.List<OpcaoTroca> trocas) {
    }

    /** Variante pela qual o item pode ser trocado. */
    public record OpcaoTroca(Long varianteId, String descricao) {
    }
}
