package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Token de cartão (provedor simulado): guarda só bandeira, BIN, final e validade — nunca o número inteiro nem o CVV. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "cartao_token")
public class CartaoToken extends BaseEntity {

    @Column(name = "token", nullable = false, length = 60, updatable = false)
    private String token;

    @Column(name = "bandeira", nullable = false, length = 20)
    private String bandeira;

    @Column(name = "bin", nullable = false, length = 6)
    private String bin;

    @Column(name = "final_cartao", nullable = false, length = 4)
    private String finalCartao;

    @Column(name = "validade_mes", nullable = false)
    private int validadeMes;

    @Column(name = "validade_ano", nullable = false)
    private int validadeAno;

    @Column(name = "titular", nullable = false, length = 80)
    private String titular;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;
}
