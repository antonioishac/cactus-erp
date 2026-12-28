package br.com.cactusdigital.erp.bi.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Faturamento de um dia por empresa × canal × (vendedor | produto | forma de pagamento). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "faturamento_dimensao_diario")
public class FaturamentoDimensaoDiario extends BaseEntity {

    @Column(name = "data_referencia", nullable = false)
    private LocalDate dataReferencia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "canal", nullable = false, length = 3)
    private String canal;

    @Enumerated(EnumType.STRING)
    @Column(name = "dimensao", nullable = false, length = 20)
    private DimensaoFaturamento dimensao;

    @Column(name = "chave", nullable = false, length = 40)
    private String chave;

    @Column(name = "nome", length = 150)
    private String nome;

    @Column(name = "quantidade_vendas", nullable = false)
    private Integer quantidadeVendas;

    @Column(name = "quantidade_itens", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeItens;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;

    /** Custo dos itens com custo conhecido; nulo = nenhum. */
    @Column(name = "custo", precision = 18, scale = 6)
    private BigDecimal custo;

    @Column(name = "valor_custeado", precision = 18, scale = 6)
    private BigDecimal valorCusteado;
}
