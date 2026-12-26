package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Item da NFC-e — copiado do snapshot já congelado em {@code ItemPedido}
 * (loja-virtual-service). Simples Nacional usa só {@code csosn}; Regime Normal (CRT 3) preenche
 * CST/alíquotas/valores de ICMS, PIS e COFINS (do cadastro do produto no ERP) e o IBS/CBS.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from nota_fiscal_consumidor p where p.id = "
        + "nota_fiscal_consumidor_id and (p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "nota_fiscal_consumidor_item")
public class NotaFiscalConsumidorItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nota_fiscal_consumidor_id", nullable = false)
    private NotaFiscalConsumidor notaFiscalConsumidor;

    @Column(name = "numero_item", nullable = false)
    private Integer numeroItem;

    @Column(name = "variante_produto_loja_id", nullable = false)
    private Long varianteProdutoLojaId;

    @Column(name = "descricao", nullable = false, length = 150)
    private String descricao;

    @Column(name = "ncm", length = 8)
    private String ncm;

    @Column(name = "csosn", length = 3)
    private String csosn;

    // ---- Regime Normal (CRT 3): tudo nulo numa nota do Simples Nacional ----

    @Column(name = "produto_erp_id")
    private Long produtoErpId;

    @Column(name = "cst_icms", length = 3)
    private String cstIcms;

    @Column(name = "aliquota_icms", precision = 9, scale = 4)
    private BigDecimal aliquotaIcms;

    @Column(name = "valor_base_icms", precision = 18, scale = 6)
    private BigDecimal valorBaseIcms;

    @Column(name = "valor_icms", precision = 18, scale = 6)
    private BigDecimal valorIcms;

    @Column(name = "cst_pis", length = 2)
    private String cstPis;

    @Column(name = "aliquota_pis", precision = 9, scale = 4)
    private BigDecimal aliquotaPis;

    @Column(name = "valor_pis", precision = 18, scale = 6)
    private BigDecimal valorPis;

    @Column(name = "cst_cofins", length = 2)
    private String cstCofins;

    @Column(name = "aliquota_cofins", precision = 9, scale = 4)
    private BigDecimal aliquotaCofins;

    @Column(name = "valor_cofins", precision = 18, scale = 6)
    private BigDecimal valorCofins;

    // ---- IBS/CBS (Reforma Tributária): nulos quando o produto não tem classificação ----

    @Column(name = "cst_ibs_cbs", length = 3)
    private String cstIbsCbs;

    @Column(name = "classificacao_ibs_cbs", length = 6)
    private String classificacaoIbsCbs;

    /** Nulo quando a classificação não exige grupo de tributação (isenção/imunidade): o item leva só CST e cClassTrib. */
    @Column(name = "valor_base_ibs_cbs", precision = 18, scale = 2)
    private BigDecimal valorBaseIbsCbs;

    @Column(name = "aliquota_ibs_uf", precision = 9, scale = 4)
    private BigDecimal aliquotaIbsUf;

    @Column(name = "valor_ibs_uf", precision = 18, scale = 2)
    private BigDecimal valorIbsUf;

    @Column(name = "aliquota_ibs_municipio", precision = 9, scale = 4)
    private BigDecimal aliquotaIbsMunicipio;

    @Column(name = "valor_ibs_municipio", precision = 18, scale = 2)
    private BigDecimal valorIbsMunicipio;

    @Column(name = "valor_ibs", precision = 18, scale = 2)
    private BigDecimal valorIbs;

    @Column(name = "aliquota_cbs", precision = 9, scale = 4)
    private BigDecimal aliquotaCbs;

    @Column(name = "valor_cbs", precision = 18, scale = 2)
    private BigDecimal valorCbs;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorUnitario;

    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal;
}
