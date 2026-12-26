package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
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
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from importacao_nfe_item m join importacao_nfe p on "
        + "p.id = m.importacao_id where m.id = item_id and (p.empresa_id is null or p.empresa_id = "
        + ":empresaId)))")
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
