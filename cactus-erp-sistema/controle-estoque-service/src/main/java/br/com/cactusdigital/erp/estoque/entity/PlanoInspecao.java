package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "plano_inspecao")
public class PlanoInspecao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "instrucoes", nullable = false, length = 1000)
    private String instrucoes;

    @Column(name = "inspecionar_producao", nullable = false)
    private boolean inspecionarProducao;

    @Column(name = "inspecionar_compra", nullable = false)
    private boolean inspecionarCompra;

    @Column(name = "ativo", nullable = false)
    private boolean ativo;
}
