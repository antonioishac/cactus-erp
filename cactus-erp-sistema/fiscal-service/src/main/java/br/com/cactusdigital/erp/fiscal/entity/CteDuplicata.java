package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Parcela da cobrança do CT-e (grupo {@code cobr/dup}). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from cte_cabecalho p where p.id = cte_cabecalho_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "cte_duplicata")
public class CteDuplicata extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cte_cabecalho_id", nullable = false)
    private CteCabecalho cteCabecalho;

    @Column(name = "numero", nullable = false, length = 60)
    private String numero;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "valor", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;
}
