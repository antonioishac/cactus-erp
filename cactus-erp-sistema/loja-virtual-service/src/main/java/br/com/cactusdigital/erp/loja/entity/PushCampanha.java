package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Campanha de marketing: enviada uma vez, só a quem deu consentimento. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "push_campanha")
public class PushCampanha extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(nullable = false, length = 100)
    private String titulo;

    @Column(nullable = false, length = 250)
    private String texto;

    @Column(name = "imagem_url", length = 500)
    private String imagemUrl;

    @Column(name = "destino_tipo", nullable = false, length = 10)
    private String destinoTipo;

    @Column(name = "destino_id")
    private Long destinoId;

    @Column(nullable = false, length = 15)
    private String segmento;

    @Column(name = "segmento_valor", length = 80)
    private String segmentoValor;

    @Column(name = "agendada_para", nullable = false)
    private Instant agendadaPara;

    /** AGENDADA, ENVIADA ou CANCELADA. */
    @Column(nullable = false, length = 10)
    private String situacao;

    @Column(name = "enviada_em")
    private Instant enviadaEm;

    @Column(nullable = false)
    private int destinatarios;
}
