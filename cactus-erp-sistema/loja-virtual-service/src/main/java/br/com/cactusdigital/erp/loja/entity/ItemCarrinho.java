package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import jakarta.persistence.Convert;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** {@code precoUnitario} é capturado no momento de adicionar ao carrinho (snapshot) — se o preço da variante mudar depois, o carrinho aberto não é afetado retroativamente. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "item_carrinho")
public class ItemCarrinho extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "carrinho_id", nullable = false)
    private Carrinho carrinho;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "variante_produto_loja_id", nullable = false)
    private VarianteProdutoLoja varianteProdutoLoja;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "preco_unitario", nullable = false, precision = 18, scale = 6)
    private BigDecimal precoUnitario;

    /** Soma das opções escolhidas; {@code null} em itens antigos (preço fica como foi gravado). */
    @Column(name = "acrescimo", precision = 18, scale = 6)
    private BigDecimal acrescimo;

    @Builder.Default
    @Convert(converter = OpcoesConverter.class)
    @Column(name = "opcoes_json", columnDefinition = "text")
    private java.util.List<OpcaoEscolhida> opcoes = new java.util.ArrayList<>();

    @Column(name = "observacao", length = 200)
    private String observacao;
}
