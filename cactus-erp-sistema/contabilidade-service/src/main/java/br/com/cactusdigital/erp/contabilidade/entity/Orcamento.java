package br.com.cactusdigital.erp.contabilidade.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

/** Valor orçado de uma conta num mês, opcionalmente por centro de custo. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "orcamento")
public class Orcamento extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "competencia", nullable = false)
    private LocalDate competencia;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(name = "centro_custo_id")
    private Long centroCustoId;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;
}
