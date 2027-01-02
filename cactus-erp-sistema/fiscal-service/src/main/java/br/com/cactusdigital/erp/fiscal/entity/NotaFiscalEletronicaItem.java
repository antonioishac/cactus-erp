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
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Item de {@link NotaFiscalEletronica} — validado contra {@code fenix.sql.NFE_DETALHE} +
 * {@code NFE_DETALHE_IMPOSTO_ICMS}/{@code _IPI}/{@code _PIS}/{@code _COFINS} (simplificado:
 * uma linha por item já com os 4 tributos achatados, em vez de 4 tabelas satélite —
 * suficiente pro cenário de venda de mercadoria comum desta fase). {@code produtoId} é
 * referência SOLTA. Tributação (CST/CSOSN/alíquotas) copiada do "resolvido padrão" já
 * cacheado no {@code Produto} (cadastro-base, Fase 1b) no momento da geração — não
 * reinvoca o motor tributário aqui.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from nota_fiscal_eletronica p where p.id = "
        + "nota_fiscal_id and (p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "nota_fiscal_eletronica_item")
public class NotaFiscalEletronicaItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nota_fiscal_id", nullable = false)
    private NotaFiscalEletronica notaFiscal;

    @Column(name = "numero_item", nullable = false)
    private Integer numeroItem;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "descricao", nullable = false, length = 120)
    private String descricao;

    @Column(name = "gtin", length = 20)
    private String gtin;

    @Column(name = "ncm", length = 8)
    private String ncm;

    @Column(name = "cfop", length = 4)
    private String cfop;

    @Column(name = "unidade", length = 6)
    private String unidade;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorUnitario;

    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal;

    @Column(name = "valor_desconto", precision = 18, scale = 6)
    private BigDecimal valorDesconto;

    /** 0 = Nacional — simplificação (Produto não guarda origem de mercadoria por item ainda, ver CLAUDE.md). */
    @Builder.Default
    @Column(name = "origem_mercadoria", length = 1)
    private String origemMercadoria = "0";

    @Column(name = "cst_icms", length = 3)
    private String cstIcms;

    @Column(name = "csosn", length = 3)
    private String csosn;

    @Column(name = "aliquota_icms", precision = 18, scale = 6)
    private BigDecimal aliquotaIcms;

    @Column(name = "valor_base_icms", precision = 18, scale = 6)
    private BigDecimal valorBaseIcms;

    @Column(name = "valor_icms", precision = 18, scale = 6)
    private BigDecimal valorIcms;

    @Column(name = "aliquota_ipi", precision = 18, scale = 6)
    private BigDecimal aliquotaIpi;

    @Column(name = "valor_ipi", precision = 18, scale = 6)
    private BigDecimal valorIpi;

    /** CST 01 (tributação normal) fixo — mesma simplificação do cactus-pdv.AcbrComandoFiscalBuilder. */
    @Builder.Default
    @Column(name = "cst_pis", length = 2)
    private String cstPis = "01";

    @Column(name = "aliquota_pis", precision = 18, scale = 6)
    private BigDecimal aliquotaPis;

    @Column(name = "valor_pis", precision = 18, scale = 6)
    private BigDecimal valorPis;

    @Builder.Default
    @Column(name = "cst_cofins", length = 2)
    private String cstCofins = "01";

    @Column(name = "aliquota_cofins", precision = 18, scale = 6)
    private BigDecimal aliquotaCofins;

    @Column(name = "valor_cofins", precision = 18, scale = 6)
    private BigDecimal valorCofins;

    // ====== Simples Nacional: cAtivSN e gTribSN, ver SimplesNacionalIbsCbs ======
    @Column(name = "codigo_atividade_sn", length = 2)
    private String codigoAtividadeSn;

    @Column(name = "aliquota_ibs_sn", precision = 7, scale = 4)
    private BigDecimal aliquotaIbsSn;

    @Column(name = "valor_ibs_sn", precision = 15, scale = 2)
    private BigDecimal valorIbsSn;

    @Column(name = "aliquota_cbs_sn", precision = 7, scale = 4)
    private BigDecimal aliquotaCbsSn;

    @Column(name = "valor_cbs_sn", precision = 15, scale = 2)
    private BigDecimal valorCbsSn;

    // ====== IBS/CBS (Reforma Tributária): CRT 3 e Simples com SimplesNacionalIbsCbs ativo, ver CalculadoraIbsCbs ======
    @Column(name = "cst_ibs_cbs", length = 3)
    private String cstIbsCbs;

    @Column(name = "classificacao_ibs_cbs", length = 6)
    private String classificacaoIbsCbs;

    @Column(name = "valor_base_ibs_cbs", precision = 15, scale = 2)
    private BigDecimal valorBaseIbsCbs;

    @Column(name = "aliquota_ibs_uf", precision = 7, scale = 4)
    private BigDecimal aliquotaIbsUf;

    @Column(name = "percentual_reducao_ibs", precision = 7, scale = 4)
    private BigDecimal percentualReducaoIbs;

    @Column(name = "aliquota_efetiva_ibs_uf", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaIbsUf;

    @Column(name = "valor_ibs_uf", precision = 15, scale = 2)
    private BigDecimal valorIbsUf;

    @Column(name = "aliquota_ibs_municipio", precision = 7, scale = 4)
    private BigDecimal aliquotaIbsMunicipio;

    @Column(name = "aliquota_efetiva_ibs_municipio", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaIbsMunicipio;

    @Column(name = "valor_ibs_municipio", precision = 15, scale = 2)
    private BigDecimal valorIbsMunicipio;

    @Column(name = "valor_ibs", precision = 15, scale = 2)
    private BigDecimal valorIbs;

    @Column(name = "aliquota_cbs", precision = 7, scale = 4)
    private BigDecimal aliquotaCbs;

    @Column(name = "percentual_reducao_cbs", precision = 7, scale = 4)
    private BigDecimal percentualReducaoCbs;

    @Column(name = "aliquota_efetiva_cbs", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaCbs;

    @Column(name = "valor_cbs", precision = 15, scale = 2)
    private BigDecimal valorCbs;

    // ---- IBS/CBS: diferimento (CST 510/515, gDif) e tributação regular (gTribRegular) — ver RegrasEmissaoIbsCbs ----
    @Column(name = "percentual_diferimento", precision = 7, scale = 4)
    private BigDecimal percentualDiferimento;

    @Column(name = "valor_diferimento_ibs_uf", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoIbsUf;

    @Column(name = "valor_diferimento_ibs_municipio", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoIbsMunicipio;

    @Column(name = "valor_diferimento_cbs", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoCbs;

    @Column(name = "cst_regular_ibs_cbs", length = 3)
    private String cstRegularIbsCbs;

    @Column(name = "classificacao_regular_ibs_cbs", length = 6)
    private String classificacaoRegularIbsCbs;

    @Column(name = "aliquota_efetiva_reg_ibs_uf", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaRegIbsUf;

    @Column(name = "valor_tributo_reg_ibs_uf", precision = 15, scale = 2)
    private BigDecimal valorTributoRegIbsUf;

    @Column(name = "aliquota_efetiva_reg_ibs_municipio", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaRegIbsMunicipio;

    @Column(name = "valor_tributo_reg_ibs_municipio", precision = 15, scale = 2)
    private BigDecimal valorTributoRegIbsMunicipio;

    @Column(name = "aliquota_efetiva_reg_cbs", precision = 7, scale = 4)
    private BigDecimal aliquotaEfetivaRegCbs;

    @Column(name = "valor_tributo_reg_cbs", precision = 15, scale = 2)
    private BigDecimal valorTributoRegCbs;

    // ---- ICMS com redução/ST/crédito SN e DIFAL, ver TributacaoIcmsNfe ----
    @Column(name = "cest", length = 7)
    private String cest;

    @Column(name = "percentual_reducao_bc", precision = 7, scale = 4)
    private BigDecimal percentualReducaoBc;

    @Column(name = "mva", precision = 9, scale = 4)
    private BigDecimal mva;

    @Column(name = "percentual_reducao_bc_st", precision = 7, scale = 4)
    private BigDecimal percentualReducaoBcSt;

    @Column(name = "aliquota_st", precision = 7, scale = 4)
    private BigDecimal aliquotaSt;

    @Column(name = "valor_base_st", precision = 15, scale = 2)
    private BigDecimal valorBaseSt;

    @Column(name = "valor_st", precision = 15, scale = 2)
    private BigDecimal valorSt;

    @Column(name = "percentual_credito_sn", precision = 7, scale = 4)
    private BigDecimal percentualCreditoSn;

    @Column(name = "valor_credito_sn", precision = 15, scale = 2)
    private BigDecimal valorCreditoSn;

    @Column(name = "valor_base_uf_destino", precision = 15, scale = 2)
    private BigDecimal valorBaseUfDestino;

    @Column(name = "aliquota_uf_destino", precision = 7, scale = 4)
    private BigDecimal aliquotaUfDestino;

    @Column(name = "aliquota_interestadual", precision = 7, scale = 4)
    private BigDecimal aliquotaInterestadual;

    @Column(name = "valor_icms_uf_destino", precision = 15, scale = 2)
    private BigDecimal valorIcmsUfDestino;

    @Column(name = "percentual_fcp_destino", precision = 7, scale = 4)
    private BigDecimal percentualFcpDestino;

    @Column(name = "valor_fcp_destino", precision = 15, scale = 2)
    private BigDecimal valorFcpDestino;

    /** Frete rateado no item (vFrete); compõe a base dos tributos. */
    @Column(name = "valor_frete", precision = 15, scale = 2)
    private BigDecimal valorFrete;

    /** Valor do item (líquido de desconto) mais o frete rateado. */
    public BigDecimal baseOperacao() {
        return valorFrete == null ? valorTotal : valorTotal.add(valorFrete);
    }
}
