package br.com.cactusdigital.erp.producao.entity;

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
@Entity
@Table(name = "ordem_producao_material")
public class OrdemProducaoMaterial extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ordem_id", nullable = false)
    private OrdemProducao ordem;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade_prevista", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadePrevista;
}
