package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * O que um agente quer fazer, com a evidência. O agente nunca grava direto no ERP: grava isto, e o aplicador do
 * tipo executa (na aprovação humana ou, com política AUTO e confiança suficiente, na hora).
 */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_proposta")
public class AgenteProposta extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "execucao_id")
    private Long execucaoId;

    @Column(nullable = false, length = 40)
    private String agente;

    @Column(nullable = false, length = 40)
    private String tipo;

    @Column(name = "referencia_tipo", nullable = false, length = 40)
    private String referenciaTipo;

    @Column(name = "referencia_id", nullable = false)
    private Long referenciaId;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(length = 1000)
    private String descricao;

    /** Dados que o aplicador precisa (ex.: id do produto, URL de origem). JSON em texto. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String payload;

    /** Por que o agente acha isso (fonte, licença, avaliação do modelo). JSON em texto. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String evidencia;

    @Column(precision = 4, scale = 3)
    private BigDecimal confianca;

    /** Falso = só informativa (política SOMENTE_SUGERIR); não há o que aprovar. */
    @Column(nullable = false)
    private boolean aplicavel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SituacaoProposta situacao;

    @Column(name = "decidido_por", length = 100)
    private String decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    @Column(name = "aplicado_em")
    private Instant aplicadoEm;

    @Column(length = 500)
    private String motivo;
}
