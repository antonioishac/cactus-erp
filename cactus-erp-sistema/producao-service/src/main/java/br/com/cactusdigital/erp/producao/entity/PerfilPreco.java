package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Percentuais sobre o preço de venda usados no markup divisor. */
@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "perfil_preco")
public class PerfilPreco extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "nome", nullable = false, length = 100)
    private String nome;

    @Column(name = "impostos_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal impostosPercentual;

    /** Comissões, taxas de cartão e de marketplace. */
    @Column(name = "taxas_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxasPercentual;

    @Column(name = "despesas_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal despesasPercentual;

    @Column(name = "lucro_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal lucroPercentual;

    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;

    /** Tudo que sai do preço além do lucro. */
    public BigDecimal deducoesPercentual() {
        return impostosPercentual.add(taxasPercentual).add(despesasPercentual);
    }
}
