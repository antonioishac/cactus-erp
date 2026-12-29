package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Mensagem transacional ao comprador (outbox). Única por (pedido, evento): cada marco do pedido avisa uma vez. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "notificacao_loja")
public class NotificacaoLoja extends BaseEntity {

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "carrinho_id")
    private Long carrinhoId;

    @Column(name = "mensalidade_id")
    private Long mensalidadeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evento", nullable = false, length = 25)
    private EventoNotificacao evento;

    @Column(name = "destinatario", nullable = false, length = 120)
    private String destinatario;

    @Column(name = "assunto", nullable = false, length = 200)
    private String assunto;

    @Column(name = "corpo", nullable = false, columnDefinition = "TEXT")
    private String corpo;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10)
    @lombok.Builder.Default
    private SituacaoNotificacao situacao = SituacaoNotificacao.PENDENTE;

    @Column(name = "tentativas", nullable = false)
    @lombok.Builder.Default
    private int tentativas = 0;

    /** Depois de uma falha, só tenta de novo a partir deste instante; {@code null} = já pode. */
    @Column(name = "proxima_tentativa")
    private Instant proximaTentativa;

    @Column(name = "ultimo_erro", length = 300)
    private String ultimoErro;

    @Column(name = "data_envio")
    private Instant dataEnvio;
}
