package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Tabela de frete própria: faixa de CEP, valor base + por kg, prazo e frete grátis opcional. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_frete_regra")
public class FreteRegraLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "nome", nullable = false, length = 80)
    private String nome;

    @Column(name = "cep_inicio", nullable = false, length = 8)
    private String cepInicio;

    @Column(name = "cep_fim", nullable = false, length = 8)
    private String cepFim;

    @Column(name = "peso_max_kg", precision = 10, scale = 3)
    private BigDecimal pesoMaxKg;

    @Builder.Default
    @Column(name = "valor_base", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorBase = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "valor_por_kg", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorPorKg = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "prazo_dias", nullable = false)
    private int prazoDias = 5;

    @Column(name = "gratis_acima", precision = 18, scale = 2)
    private BigDecimal gratisAcima;

    @Builder.Default
    @Column(name = "situacao", nullable = false)
    private Situacao situacao = Situacao.ATIVO;

}
