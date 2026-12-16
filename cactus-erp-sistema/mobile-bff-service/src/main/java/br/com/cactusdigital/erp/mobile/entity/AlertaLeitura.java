package br.com.cactusdigital.erp.mobile.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Marca de leitura de um alerta por um usuário (cada usuário lê o seu). */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "alerta_leitura")
public class AlertaLeitura extends BaseEntity {

    @Column(name = "alerta_id", nullable = false)
    private Long alertaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "lido_em", nullable = false)
    private Instant lidoEm;
}
