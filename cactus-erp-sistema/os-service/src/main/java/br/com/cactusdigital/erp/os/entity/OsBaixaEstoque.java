package br.com.cactusdigital.erp.os.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/** Peça baixada no encerramento da OS; o {@code id} é o {@code origemId} do movimento no estoque. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "os_baixa_estoque")
public class OsBaixaEstoque extends BaseEntity {

    @Column(name = "os_abertura_id", nullable = false)
    private Long osAberturaId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;
}
