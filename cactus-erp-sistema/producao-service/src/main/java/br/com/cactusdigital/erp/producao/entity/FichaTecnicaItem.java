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
import java.math.MathContext;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from ficha_tecnica p where p.id = ficha_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "ficha_tecnica_item")
public class FichaTecnicaItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ficha_id", nullable = false)
    private FichaTecnica ficha;

    @Column(name = "sequencia", nullable = false)
    private int sequencia;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    /** Quantidade líquida, na unidade informada na ficha. */
    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "unidade", nullable = false, length = 10)
    private String unidade;

    /** Quantas unidades de estoque do insumo equivalem a 1 unidade da ficha. */
    @Column(name = "fator_conversao", nullable = false, precision = 18, scale = 9)
    private BigDecimal fatorConversao;

    @Column(name = "perda_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal perdaPercentual;

    /** Consumo bruto na unidade de estoque do insumo: líquido ÷ (1 − perda%). */
    public BigDecimal consumoBruto() {
        BigDecimal aproveitamento = BigDecimal.ONE.subtract(perdaPercentual.movePointLeft(2));
        return quantidade.multiply(fatorConversao).divide(aproveitamento, MathContext.DECIMAL64);
    }
}
