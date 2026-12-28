package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.math.BigDecimal;
import java.time.Instant;

/** Visão pública mínima do pedido (sem CPF, e-mail ou endereço): vai para quem tem o token do carrinho. */
public record AcompanhamentoPedidoResponse(
        Long pedidoId,
        SituacaoPedido situacao,
        BigDecimal valorTotal,
        String servicoFrete,
        Integer prazoFreteDias,
        String transportadora,
        String codigoRastreio,
        Instant dataCriacao,
        br.com.cactusdigital.erp.loja.entity.EtapaDelivery etapa,
        Integer tempoEstimadoMin,
        br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja formaPagamento,
        BigDecimal trocoPara,
        String entregadorNome,
        String codigoEntrega) {
}
