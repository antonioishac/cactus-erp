package br.com.cactusdigital.erp.estoque.entity;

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

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inspecao_qualidade")
public class InspecaoQualidade extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "bloqueio_id", nullable = false)
    private Long bloqueioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem_tipo", nullable = false, length = 25)
    private OrigemMovimentoEstoque origemTipo;

    @Column(name = "origem_id")
    private Long origemId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10)
    private SituacaoInspecao situacao = SituacaoInspecao.PENDENTE;

    /** Itens copiados do plano na entrada, um por linha. */
    @Column(name = "checklist", length = 1000)
    private String checklist;

    @Column(name = "quantidade_amostra", precision = 18, scale = 6)
    private BigDecimal quantidadeAmostra;

    @Column(name = "resultado_checklist", length = 4000)
    private String resultadoChecklist;

    @Column(name = "parecer", length = 500)
    private String parecer;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "data_decisao")
    private Instant dataDecisao;
}
