package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;

/** A empresa é a do depósito. {@code valorUnitario}: custo na remessa (enviada) ou preço combinado (recebida). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "consignacao")
public class Consignacao extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoConsignacao tipo;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "parceiro_nome", nullable = false, length = 150)
    private String parceiroNome;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "quantidade_devolvida", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeDevolvida = BigDecimal.ZERO;

    @Column(name = "quantidade_acertada", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeAcertada = BigDecimal.ZERO;

    @Column(name = "valor_unitario", precision = 18, scale = 6)
    private BigDecimal valorUnitario;

    @Column(name = "observacao", length = 200)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoConsignacao situacao = SituacaoConsignacao.ABERTA;

    public BigDecimal getQuantidadePendente() {
        return quantidade.subtract(quantidadeDevolvida).subtract(quantidadeAcertada);
    }
}
