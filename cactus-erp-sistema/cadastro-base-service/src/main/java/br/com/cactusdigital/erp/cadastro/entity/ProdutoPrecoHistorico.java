package br.com.cactusdigital.erp.cadastro.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "produto_preco_historico")
public class ProdutoPrecoHistorico extends BaseEntity {

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "preco_anterior", precision = 18, scale = 6)
    private BigDecimal precoAnterior;

    @Column(name = "preco_novo", precision = 18, scale = 6)
    private BigDecimal precoNovo;

    @Column(name = "origem", nullable = false, length = 20)
    private String origem;
}
