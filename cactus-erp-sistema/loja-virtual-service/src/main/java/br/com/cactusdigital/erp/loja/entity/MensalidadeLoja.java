package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Cobrança mensal do plano de uma loja; única por loja e competência. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "mensalidade_loja")
public class MensalidadeLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    /** AAAA-MM. */
    @Column(name = "competencia", nullable = false, length = 7)
    private String competencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "plano", nullable = false, length = 15)
    private PlanoAssinatura plano;

    @Column(name = "valor", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;

    @Column(name = "vencimento", nullable = false)
    private LocalDate vencimento;

    @lombok.Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_cobranca", nullable = false, length = 10)
    private SituacaoMensalidade situacaoCobranca = SituacaoMensalidade.ABERTA;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;
}
