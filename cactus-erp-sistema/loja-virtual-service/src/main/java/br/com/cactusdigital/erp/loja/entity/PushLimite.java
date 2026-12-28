package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Limites de marketing da loja; sem linha valem os padrões. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "push_limite")
public class PushLimite extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "por_dia", nullable = false)
    private int porDia;

    @Column(name = "por_semana", nullable = false)
    private int porSemana;

    @Column(name = "silencio_de", nullable = false)
    private int silencioDe;

    @Column(name = "silencio_ate", nullable = false)
    private int silencioAte;
}
