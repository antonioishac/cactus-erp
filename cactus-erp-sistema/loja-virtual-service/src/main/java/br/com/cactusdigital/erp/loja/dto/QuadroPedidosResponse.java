package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Pedidos agrupados por situação para a visão kanban; cada coluna traz os mais recentes e o total real. */
public record QuadroPedidosResponse(List<Coluna> colunas) {

    public record Coluna(SituacaoPedido situacao, long total, BigDecimal valorTotal, List<Cartao> pedidos) {}

    public record Cartao(Long id, String clienteNome, BigDecimal valorTotal, int itens, String formaPagamento,
            String codigoRastreio, Instant dataCriacao,
            br.com.cactusdigital.erp.loja.entity.EtapaDelivery etapa, boolean retirada, Integer tempoEstimadoMin) {}
}
