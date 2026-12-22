package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Par extrato x lançamento sugerido pelo agente, com a pontuação por critério e a justificativa. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "conciliacao_sugestao")
public class ConciliacaoSugestao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "execucao_id")
    private Long execucaoId;

    @Column(name = "conta_bancaria_id", nullable = false)
    private Long contaBancariaId;

    @Column(name = "extrato_item_id", nullable = false)
    private Long extratoItemId;

    @Column(name = "movimento_id", nullable = false)
    private Long movimentoId;

    @Column(name = "data_extrato", nullable = false)
    private LocalDate dataExtrato;

    @Column(name = "historico_extrato", length = 255)
    private String historicoExtrato;

    @Column(name = "valor_extrato", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorExtrato;

    @Column(name = "data_movimento", nullable = false)
    private LocalDate dataMovimento;

    @Column(name = "historico_movimento", length = 255)
    private String historicoMovimento;

    @Column(name = "valor_movimento", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorMovimento;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal pontuacao;

    @Column(name = "pontuacao_valor", nullable = false, precision = 4, scale = 3)
    private BigDecimal pontuacaoValor;

    @Column(name = "pontuacao_data", nullable = false, precision = 4, scale = 3)
    private BigDecimal pontuacaoData;

    @Column(name = "pontuacao_texto", nullable = false, precision = 4, scale = 3)
    private BigDecimal pontuacaoTexto;

    @Column(nullable = false, length = 500)
    private String justificativa;

    /** O modelo foi chamado para escolher entre opções empatadas. */
    @Column(name = "desempate_modelo", nullable = false)
    private boolean desempateModelo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SituacaoSugestao situacao;

    @Column(name = "decidido_por", length = 100)
    private String decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    @Column(length = 500)
    private String motivo;

    /** Última falha ao conciliar no financeiro (a sugestão continua PROPOSTA e pode ser tentada de novo). */
    @Column(name = "erro_aplicacao", length = 500)
    private String erroAplicacao;
}
