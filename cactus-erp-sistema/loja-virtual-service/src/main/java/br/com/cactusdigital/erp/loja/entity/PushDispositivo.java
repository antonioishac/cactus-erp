package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Aparelho do app numa loja. O token é a prova de posse; o vínculo com o comprador vem só da sessão dele. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "push_dispositivo")
public class PushDispositivo extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "cliente_loja_id")
    private Long clienteLojaId;

    @Column(nullable = false, length = 512)
    private String token;

    @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String tokenHash;

    @Column(nullable = false, length = 10)
    private String plataforma;

    @Column(name = "aceita_marketing", nullable = false)
    private boolean aceitaMarketing;

    @Column(name = "consentimento_em")
    private Instant consentimentoEm;

    @Column(name = "revogado_em")
    private Instant revogadoEm;

    @Column(nullable = false)
    private boolean ativo;
}
