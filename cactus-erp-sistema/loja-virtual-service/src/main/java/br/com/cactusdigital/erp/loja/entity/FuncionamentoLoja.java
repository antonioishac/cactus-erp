package br.com.cactusdigital.erp.loja.entity;

import java.util.ArrayList;
import java.util.List;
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
@Table(name = "funcionamento_loja")
public class FuncionamentoLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false, unique = true)
    private Long lojaId;

    @Column(name = "fechada_agora", nullable = false)
    private boolean fechadaAgora;

    @Builder.Default
    @Convert(converter = TurnosConverter.class)
    @Column(name = "turnos_json", columnDefinition = "text")
    private List<Turno> turnos = new ArrayList<>();
}
