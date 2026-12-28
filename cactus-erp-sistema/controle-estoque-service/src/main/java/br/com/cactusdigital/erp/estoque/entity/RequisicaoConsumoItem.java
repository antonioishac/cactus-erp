package br.com.cactusdigital.erp.estoque.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class RequisicaoConsumoItem {

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    /** Custo da baixa, preenchido no atendimento. */
    @Column(name = "custo_unitario", precision = 18, scale = 6)
    private BigDecimal custoUnitario;
}
