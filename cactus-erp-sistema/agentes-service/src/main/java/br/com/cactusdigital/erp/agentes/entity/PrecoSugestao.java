package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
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

/** Reajuste ou promoção de preço sugerido pelo agente, com custo, margens e justificativa. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "preco_sugestao")
public class PrecoSugestao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "execucao_id")
    private Long execucaoId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "produto_nome", nullable = false)
    private String produtoNome;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private Motivo tipo;

    @Column(name = "custo_efetivo", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoEfetivo;

    @Column(name = "preco_atual", nullable = false, precision = 18, scale = 6)
    private BigDecimal precoAtual;

    @Column(name = "preco_sugerido", nullable = false, precision = 18, scale = 6)
    private BigDecimal precoSugerido;

    @Column(name = "margem_atual", nullable = false, precision = 7, scale = 4)
    private BigDecimal margemAtual;

    @Column(name = "margem_sugerida", nullable = false, precision = 7, scale = 4)
    private BigDecimal margemSugerida;

    @Column(name = "quantidade_parada", precision = 18, scale = 6)
    private BigDecimal quantidadeParada;

    @Column(nullable = false, length = 600)
    private String justificativa;

    /** Comentário opcional do modelo (só texto de apoio; nunca altera preço). */
    @Column(name = "comentario_modelo", length = 300)
    private String comentarioModelo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SituacaoSugestao situacao;

    @Column(name = "decidido_por", length = 100)
    private String decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    @Column(length = 500)
    private String motivo;

    /** Última falha ao aplicar no cadastro (a sugestão continua PROPOSTA e pode ser tentada de novo). */
    @Column(name = "erro_aplicacao", length = 500)
    private String erroAplicacao;
}
