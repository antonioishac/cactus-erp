package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Cupom de desconto de uma loja; o contador de usos só é alterado com o cupom travado ({@code FOR UPDATE}). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "cupom_loja")
public class CupomLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "codigo", nullable = false, length = 30)
    private String codigo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 12)
    private TipoCupom tipo;

    @Column(name = "valor", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_minimo", precision = 18, scale = 2)
    private BigDecimal valorMinimo;

    @Column(name = "valido_ate")
    private LocalDate validoAte;

    @Column(name = "usos_maximos")
    private Integer usosMaximos;

    @Column(name = "usos_realizados", nullable = false)
    @lombok.Builder.Default
    private int usosRealizados = 0;

    @Column(name = "situacao", nullable = false, length = 1)
    @lombok.Builder.Default
    private Situacao situacao = Situacao.ATIVO;

    /** Aplicado no checkout sem o comprador informar o código. */
    @Column(name = "automatico", nullable = false)
    private boolean automatico;

    /** Restringe o cupom aos itens desta categoria ({@code null} = pedido todo). */
    @Column(name = "categoria_loja_id")
    private Long categoriaLojaId;

    /** Restringe o cupom aos itens deste produto; vale mais que a categoria. */
    @Column(name = "produto_loja_id")
    private Long produtoLojaId;

    /** Parte do pedido sobre a qual o cupom age: o subtotal todo, ou só os itens do produto/categoria. */
    public BigDecimal base(BigDecimal subtotal, java.util.Map<Long, BigDecimal> porCategoria, java.util.Map<Long, BigDecimal> porProduto) {
        if (produtoLojaId != null) {
            return porProduto.getOrDefault(produtoLojaId, BigDecimal.ZERO);
        }
        return categoriaLojaId == null ? subtotal : porCategoria.getOrDefault(categoriaLojaId, BigDecimal.ZERO);
    }

    /** Ativo, dentro da validade, com usos disponíveis e subtotal acima do mínimo. */
    public boolean valePara(BigDecimal subtotal, LocalDate hoje) {
        return situacao == Situacao.ATIVO
                && (validoAte == null || !validoAte.isBefore(hoje))
                && (usosMaximos == null || usosRealizados < usosMaximos)
                && subtotal.signum() > 0
                && (valorMinimo == null || subtotal.compareTo(valorMinimo) >= 0);
    }

    /** Desconto sobre o subtotal, nunca maior que ele e arredondado a centavos. */
    public BigDecimal calcularDesconto(BigDecimal subtotal) {
        BigDecimal bruto = tipo == TipoCupom.PERCENTUAL
                ? subtotal.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : valor;
        return bruto.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }
}
