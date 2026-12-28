package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Assunto e texto de um e-mail da loja para um evento; campo nulo usa o padrão. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_email_modelo")
public class ModeloEmailLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evento", nullable = false, length = 40)
    private EventoNotificacao evento;

    @Column(name = "assunto", length = 150)
    private String assunto;

    @Column(name = "texto", length = 2000)
    private String texto;
}
