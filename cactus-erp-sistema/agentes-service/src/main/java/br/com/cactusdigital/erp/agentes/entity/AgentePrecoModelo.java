package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Preço em R$ por milhão de tokens de um modelo, informado pelo admin da empresa. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_preco_modelo")
public class AgentePrecoModelo extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 100)
    private String modelo;

    @Column(name = "preco_entrada_milhao", nullable = false, precision = 12, scale = 4)
    private BigDecimal precoEntradaMilhao;

    @Column(name = "preco_saida_milhao", nullable = false, precision = 12, scale = 4)
    private BigDecimal precoSaidaMilhao;
}
