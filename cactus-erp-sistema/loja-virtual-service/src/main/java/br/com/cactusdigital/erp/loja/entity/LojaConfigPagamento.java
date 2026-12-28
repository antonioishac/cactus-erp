package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Regras de pagamento de uma loja: parcelamento, validade do PIX/boleto e limites do antifraude. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_config_pagamento")
public class LojaConfigPagamento extends BaseEntity {

    @Column(name = "loja_id", nullable = false, updatable = false)
    private Long lojaId;

    @Column(name = "parcelas_max", nullable = false)
    @lombok.Builder.Default
    private int parcelasMax = 12;

    @Column(name = "parcelas_sem_juros", nullable = false)
    @lombok.Builder.Default
    private int parcelasSemJuros = 3;

    @Column(name = "juros_mensal_percent", nullable = false, precision = 6, scale = 3)
    @lombok.Builder.Default
    private BigDecimal jurosMensalPercent = new BigDecimal("1.990");

    @Column(name = "parcela_minima", nullable = false, precision = 10, scale = 2)
    @lombok.Builder.Default
    private BigDecimal parcelaMinima = new BigDecimal("5.00");

    @Column(name = "pix_expiracao_minutos", nullable = false)
    @lombok.Builder.Default
    private int pixExpiracaoMinutos = 30;

    @lombok.Builder.Default
    @Column(name = "pix_ativo", nullable = false)
    private boolean pixAtivo = true;

    @lombok.Builder.Default
    @Column(name = "cartao_ativo", nullable = false)
    private boolean cartaoAtivo = true;

    @lombok.Builder.Default
    @Column(name = "boleto_ativo", nullable = false)
    private boolean boletoAtivo = true;

    @lombok.Builder.Default
    @Column(name = "na_entrega_ativo", nullable = false)
    private boolean naEntregaAtivo = false;

    @Column(name = "boleto_vencimento_dias", nullable = false)
    @lombok.Builder.Default
    private int boletoVencimentoDias = 3;

    @Column(name = "antifraude_valor_analise", nullable = false, precision = 12, scale = 2)
    @lombok.Builder.Default
    private BigDecimal antifraudeValorAnalise = new BigDecimal("3000.00");

    @Column(name = "antifraude_valor_recusa", nullable = false, precision = 12, scale = 2)
    @lombok.Builder.Default
    private BigDecimal antifraudeValorRecusa = new BigDecimal("15000.00");
}
