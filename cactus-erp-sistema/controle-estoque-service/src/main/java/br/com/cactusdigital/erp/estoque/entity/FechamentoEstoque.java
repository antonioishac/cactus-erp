package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Histórico de fechamentos e reaberturas: vale o último da empresa. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "fechamento_estoque")
public class FechamentoEstoque extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "data_limite")
    private LocalDate dataLimite;

    @Column(name = "observacao", length = 200)
    private String observacao;
}
