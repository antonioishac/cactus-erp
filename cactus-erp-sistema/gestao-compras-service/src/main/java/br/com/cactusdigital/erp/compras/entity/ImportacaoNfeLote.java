package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "importacao_nfe_lote")
public class ImportacaoNfeLote extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private ImportacaoNfeItem item;
    private String codigo;
    private BigDecimal quantidade;
    private LocalDate dataFabricacao;
    private LocalDate dataValidade;
    private Long loteId;
    private BigDecimal quantidadeEstoque;
}
