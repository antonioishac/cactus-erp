package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from ficha_tecnica p where p.id = ficha_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "ficha_tecnica_operacao")
public class FichaOperacao extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ficha_id", nullable = false)
    private FichaTecnica ficha;

    @Column(name = "sequencia", nullable = false, updatable = true)
    private int sequencia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centro_id", nullable = false)
    private CentroTrabalho centro;

    @Column(name = "descricao", nullable = false, length = 150)
    private String descricao;

    @Column(name = "tempo_preparacao_min", nullable = false, precision = 12, scale = 4)
    private BigDecimal tempoPreparacaoMin;

    @Column(name = "tempo_execucao_min", nullable = false, precision = 12, scale = 4)
    private BigDecimal tempoExecucaoMin;

    /** Preparação uma vez, execução por execução da ficha. */
    public BigDecimal minutos(BigDecimal execucoes) {
        return tempoPreparacaoMin.add(tempoExecucaoMin.multiply(execucoes, java.math.MathContext.DECIMAL64));
    }
}
