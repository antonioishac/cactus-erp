package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

/** Marca a competência já gerada: é o que torna a geração idempotente. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "titulo_recorrente_geracao")
public class TituloRecorrenteGeracao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "recorrente_id", nullable = false)
    private Long recorrenteId;

    @Column(name = "competencia", nullable = false)
    private LocalDate competencia;

    @Column(name = "titulo_id", nullable = false)
    private Long tituloId;
}
