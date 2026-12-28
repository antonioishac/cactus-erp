package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "push_automacao")
public class PushAutomacao extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoAutomacaoPush tipo;

    @Column(nullable = false)
    private boolean ativa;

    @Column(nullable = false, length = 100)
    private String titulo;

    @Column(nullable = false, length = 250)
    private String texto;

    @Column(nullable = false)
    private int prazo;
}
