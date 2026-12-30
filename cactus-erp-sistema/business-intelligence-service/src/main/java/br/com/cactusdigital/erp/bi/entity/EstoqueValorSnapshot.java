package br.com.cactusdigital.erp.bi.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Snapshot do valor de estoque por produto×depósito numa data de referência — gerado a
 * partir de {@code saldo_estoque} (JDBC direto no controle-estoque-service). Idempotente
 * por {@code (dataReferencia, depositoId, produtoId)}: o ETL deleta e reinsere a mesma
 * referência a cada execução, reprocessável sem duplicar. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or deposito_id in "
        + "(select d.deposito_id from deposito_dim d where d.empresa_id = :empresaId))")
@Entity
@Table(name = "estoque_valor_snapshot")
public class EstoqueValorSnapshot extends BaseEntity {

    @Column(name = "data_referencia", nullable = false)
    private LocalDate dataReferencia;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "custo_medio_ponderado", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoMedioPonderado;

    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal;
}
