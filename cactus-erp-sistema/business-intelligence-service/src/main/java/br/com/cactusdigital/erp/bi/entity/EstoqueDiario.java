package br.com.cactusdigital.erp.bi.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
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

/** Valor do estoque e CMV do dia por empresa. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "estoque_diario")
public class EstoqueDiario extends BaseEntity {

    @Column(name = "data_referencia", nullable = false)
    private LocalDate dataReferencia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "valor_estoque", precision = 18, scale = 6)
    private BigDecimal valorEstoque;

    @Column(name = "cmv", nullable = false, precision = 18, scale = 6)
    private BigDecimal cmv;
}
