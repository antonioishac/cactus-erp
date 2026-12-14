package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Tentativa de pagamento de um {@link Pedido} num gateway; única por (gateway, referência externa). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "pagamento_pedido")
public class PagamentoPedido extends BaseEntity {

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "gateway", nullable = false, length = 30)
    private String gateway;

    @Column(name = "referencia_externa", nullable = false, length = 80)
    private String referenciaExterna;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    private FormaPagamentoLoja formaPagamento;

    @Column(name = "valor", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    @lombok.Builder.Default
    private SituacaoPagamento situacao = SituacaoPagamento.PENDENTE;

    @Column(name = "codigo_pagamento", length = 500)
    private String codigoPagamento;
}
