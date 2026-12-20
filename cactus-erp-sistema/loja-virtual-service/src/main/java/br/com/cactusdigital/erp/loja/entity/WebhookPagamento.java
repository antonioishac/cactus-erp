package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Webhook de gateway como recebido (corpo bruto), para auditoria e reprocessamento. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "webhook_pagamento")
public class WebhookPagamento extends BaseEntity {

    @Column(name = "gateway", nullable = false, length = 30)
    private String gateway;

    @Column(name = "referencia_externa", length = 80)
    private String referenciaExterna;

    @Column(name = "corpo", nullable = false, columnDefinition = "TEXT")
    private String corpo;

    @Column(name = "assinatura_valida", nullable = false)
    private boolean assinaturaValida;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 12)
    private SituacaoWebhook situacao;

    @Column(name = "erro", length = 300)
    private String erro;

    @Column(name = "tentativas", nullable = false)
    @lombok.Builder.Default
    private int tentativas = 0;

    @Column(name = "data_processamento")
    private Instant dataProcessamento;
}
