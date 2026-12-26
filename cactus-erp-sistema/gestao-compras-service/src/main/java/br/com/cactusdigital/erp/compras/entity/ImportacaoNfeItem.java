package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from importacao_nfe p where p.id = importacao_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "importacao_nfe_item")
public class ImportacaoNfeItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "importacao_id")
    private ImportacaoNfe importacao;
    private int numeroItem;
    private String codigoFornecedor;
    private String gtin;
    private String gtinTributavel;
    private String descricao;
    private String ncm;
    private String cest;
    private String cfop;
    private String unidade;
    private BigDecimal quantidade;
    @Column(precision = 21, scale = 10)
    private BigDecimal valorUnitario;
    private String unidadeTributavel;
    private BigDecimal quantidadeTributavel;
    private BigDecimal valorProduto;
    private BigDecimal valorDesconto;
    private BigDecimal valorFrete;
    private BigDecimal valorSeguro;
    private BigDecimal valorOutras;
    private BigDecimal valorIpi;
    private BigDecimal valorIi;
    private BigDecimal valorSt;
    private Long produtoId;
    private BigDecimal fatorConversao;
    @Enumerated(EnumType.STRING)
    private VinculoProduto vinculo;
    private Long depositoId;
    private BigDecimal quantidadeEstoque;
    private BigDecimal custoUnitario;

    @Builder.Default
    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ImportacaoNfeLote> lotes = new ArrayList<>();
}
