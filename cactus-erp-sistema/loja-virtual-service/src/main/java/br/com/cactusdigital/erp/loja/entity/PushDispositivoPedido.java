package br.com.cactusdigital.erp.loja.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import lombok.*;

/** Pedido sem login acompanhado por um aparelho (ver {@code PushService#acompanhar}). */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "push_dispositivo_pedido")
@IdClass(PushDispositivoPedido.Chave.class)
public class PushDispositivoPedido {

    @Id
    @Column(name = "dispositivo_id")
    private Long dispositivoId;

    @Id
    @Column(name = "pedido_id")
    private Long pedidoId;

    @EqualsAndHashCode
    public static class Chave implements Serializable {
        private Long dispositivoId;
        private Long pedidoId;
    }
}
