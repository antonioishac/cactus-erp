package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Notificação de um aparelho: aparece na central e é a outbox do envio. Única por (aparelho, chave). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "push_notificacao")
public class PushNotificacao extends BaseEntity {

    @Column(name = "dispositivo_id", nullable = false)
    private Long dispositivoId;

    @Column(name = "campanha_id")
    private Long campanhaId;

    @Column(nullable = false, length = 60)
    private String chave;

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SituacaoNotificacao situacao;

    @Column(nullable = false)
    private int tentativas;

    @Column(name = "ultimo_erro", length = 300)
    private String ultimoErro;

    @Column(name = "data_envio")
    private Instant dataEnvio;

    @Column(name = "lida_em")
    private Instant lidaEm;
}
