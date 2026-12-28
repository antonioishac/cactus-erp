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
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from ordem_producao p where p.id = ordem_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "ordem_producao_operacao")
public class OrdemProducaoOperacao extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ordem_id", nullable = false)
    private OrdemProducao ordem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centro_id", nullable = false)
    private CentroTrabalho centro;

    @Column(name = "descricao", nullable = false, length = 150)
    private String descricao;

    @Column(name = "minutos_previstos", nullable = false, precision = 18, scale = 4)
    private BigDecimal minutosPrevistos;

    @Column(name = "custo_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoHora;

    @Column(name = "custo_maquina_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoMaquinaHora = BigDecimal.ZERO;

    @Column(name = "custo_indireto_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoIndiretoHora = BigDecimal.ZERO;
}
