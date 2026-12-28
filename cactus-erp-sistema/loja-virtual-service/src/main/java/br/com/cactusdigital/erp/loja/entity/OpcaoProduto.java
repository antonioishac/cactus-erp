package br.com.cactusdigital.erp.loja.entity;

import java.math.BigDecimal;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "opcao_produto")
public class OpcaoProduto extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grupo_opcao_id", nullable = false)
    private GrupoOpcao grupo;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal preco;

    @Column(nullable = false)
    private boolean ativa;

    @Column(nullable = false)
    private int ordem;
}
