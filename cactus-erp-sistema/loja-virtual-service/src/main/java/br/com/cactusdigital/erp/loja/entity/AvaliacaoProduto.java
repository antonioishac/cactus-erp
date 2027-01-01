package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "avaliacao_produto")
public class AvaliacaoProduto extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "produto_loja_id", nullable = false)
    private Long produtoLojaId;

    @Column(name = "cliente_loja_id", nullable = false)
    private Long clienteLojaId;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "nota", nullable = false)
    private int nota;

    @Column(name = "comentario", length = 500)
    private String comentario;

    @Column(name = "oculta", nullable = false)
    private boolean oculta;

    @Column(name = "resposta", length = 500)
    private String resposta;

    @Column(name = "aguardando_aprovacao", nullable = false)
    private boolean aguardandoAprovacao;
}
