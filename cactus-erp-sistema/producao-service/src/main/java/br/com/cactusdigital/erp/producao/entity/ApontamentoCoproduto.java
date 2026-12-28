package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from apontamento m join ordem_producao p on p.id = "
        + "m.ordem_id where m.id = apontamento_id and (p.empresa_id is null or p.empresa_id = "
        + ":empresaId)))")
@Entity
@Table(name = "apontamento_coproduto")
public class ApontamentoCoproduto extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "apontamento_id", nullable = false)
    private Apontamento apontamento;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    /** Parte do custo do apontamento (material + operação) que este item leva; zero = subproduto sem custo. */
    @Column(name = "percentual_custo", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualCusto = BigDecimal.ZERO;

    @Column(name = "custo_unitario", precision = 18, scale = 6)
    private BigDecimal custoUnitario;

    @Column(name = "movimento_id")
    private Long movimentoId;
}
