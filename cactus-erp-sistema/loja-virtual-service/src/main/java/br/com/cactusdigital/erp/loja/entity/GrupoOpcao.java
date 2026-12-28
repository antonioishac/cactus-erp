package br.com.cactusdigital.erp.loja.entity;

import java.util.ArrayList;
import java.util.List;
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
@Table(name = "grupo_opcao")
public class GrupoOpcao extends BaseEntity {

    @Column(name = "produto_loja_id", nullable = false)
    private Long produtoLojaId;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(name = "min_escolhas", nullable = false)
    private int minEscolhas;

    @Column(name = "max_escolhas", nullable = false)
    private int maxEscolhas;

    @Enumerated(EnumType.STRING)
    @Column(name = "regra_preco", nullable = false, length = 10)
    private RegraPrecoOpcao regraPreco;

    @Column(nullable = false)
    private int ordem;

    @Builder.Default
    @OneToMany(mappedBy = "grupo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem, id")
    private List<OpcaoProduto> opcoes = new ArrayList<>();
}
