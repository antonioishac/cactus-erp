package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Regras de delivery da loja. Sem linha, nada muda no checkout. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_entrega")
public class EntregaLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false, unique = true)
    private Long lojaId;

    @Column(name = "pedido_minimo", precision = 18, scale = 2)
    private BigDecimal pedidoMinimo;

    @Column(name = "tempo_entrega_min")
    private Integer tempoEntregaMin;

    @Column(name = "tempo_retirada_min")
    private Integer tempoRetiradaMin;

    @Column(name = "somente_bairro", nullable = false)
    private boolean somenteBairro;

    @Builder.Default
    @Convert(converter = BairrosConverter.class)
    @Column(name = "bairros_json", columnDefinition = "text")
    private List<BairroEntrega> bairros = new ArrayList<>();
}
