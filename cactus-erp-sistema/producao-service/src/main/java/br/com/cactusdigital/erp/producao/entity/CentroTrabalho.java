package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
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
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "centro_trabalho")
public class CentroTrabalho extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "nome", nullable = false, length = 100)
    private String nome;

    @Column(name = "capacidade_horas_dia", nullable = false, precision = 9, scale = 2)
    private BigDecimal capacidadeHorasDia;

    @Column(name = "custo_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoHora;

    @Column(name = "custo_maquina_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoMaquinaHora = BigDecimal.ZERO;

    @Column(name = "custo_indireto_hora", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoIndiretoHora = BigDecimal.ZERO;

    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;
}
