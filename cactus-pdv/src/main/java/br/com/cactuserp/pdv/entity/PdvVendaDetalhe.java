package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Item (linha) de uma venda no PDV.
 *
 * <p>Mapeia a tabela {@code PDV_VENDA_DETALHE}. Cada bip de produto na tela
 * gera um registro desta entidade, sempre vinculado a um {@link PdvVendaCabecalho}.
 *
 * <p>Itens cancelados <b>nunca</b> são removidos fisicamente — apenas marcados
 * com {@link #cancelado} = {@link SimNao#S}. Isso preserva a auditoria fiscal
 * (PAF-NFC-e exige rastro de todas as operações).
 */
@Entity
@Table(name = "PDV_VENDA_DETALHE")
@Getter
@Setter
public class PdvVendaDetalhe {

    // ====== Identificação ====================================================
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    // ====== Relacionamentos ==================================================
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PRODUTO", nullable = false)
    private Produto produto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PDV_VENDA_CABECALHO", nullable = false)
    private PdvVendaCabecalho pdvVendaCabecalho;

    // ====== Identificação fiscal do item =====================================
    @Column(name = "CFOP")
    private Integer cfop;

    @Column(name = "GTIN", length = 14)
    private String gtin;

    @Column(name = "CCF")
    private Integer ccf;

    @Column(name = "COO")
    private Integer coo;

    @Column(name = "ITEM")
    private Integer item; // número sequencial do item no cupom

    @Column(name = "VERSAO", nullable = false)
    private Integer versao;

    // ====== Quantidade e valores =============================================
    @Column(name = "QUANTIDADE", precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "VALOR_UNITARIO", precision = 18, scale = 6)
    private BigDecimal valorUnitario;

    @Column(name = "VALOR_TOTAL", precision = 18, scale = 6)
    private BigDecimal valorTotal;

    /** Acréscimo unitário dos adicionais, já incluído no valor unitário; linha com adicional não agrupa. */
    @Column(name = "VALOR_OPCOES", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorOpcoes = BigDecimal.ZERO;

    /** Adicionais/opções escolhidos; nulo quando o item não tem. */
    @Column(name = "TEXTO_OPCOES", length = 255)
    private String textoOpcoes;

    /** Vendedor do item (cadastro do ERP); nulo = o vendedor da venda. */
    @Column(name = "ID_VENDEDOR_ERP")
    private Long idVendedorErp;

    @Column(name = "NOME_VENDEDOR", length = 100)
    private String nomeVendedor;

    @Column(name = "VALOR_TOTAL_ITEM", precision = 18, scale = 6)
    private BigDecimal valorTotalItem;

    // ====== ICMS =============================================================
    @Column(name = "VALOR_BASE_ICMS", precision = 18, scale = 6)
    private BigDecimal valorBaseIcms;

    @Column(name = "TAXA_ICMS", precision = 18, scale = 6)
    private BigDecimal taxaIcms;

    @Column(name = "VALOR_ICMS", precision = 18, scale = 6)
    private BigDecimal valorIcms;

    // ====== Descontos / Acréscimos ===========================================
    @Column(name = "TAXA_DESCONTO", precision = 18, scale = 6)
    private BigDecimal taxaDesconto;

    @Column(name = "VALOR_DESCONTO", precision = 18, scale = 6)
    private BigDecimal valorDesconto;

    @Column(name = "TAXA_ACRESCIMO", precision = 18, scale = 6)
    private BigDecimal taxaAcrescimo;

    @Column(name = "VALOR_ACRESCIMO", precision = 18, scale = 6)
    private BigDecimal valorAcrescimo;

    @Column(name = "VALOR_DESCONTO_ITEM", precision = 18, scale = 6)
    private BigDecimal valorDescontoItem;

    @Column(name = "VALOR_DESCONTO_RATEIO", precision = 18, scale = 6)
    private BigDecimal valorDescontoRateio;

    /** Desconto de combo / leve X pague Y, recalculado a cada item incluído ou cancelado. */
    @Column(name = "VALOR_DESCONTO_OFERTA", precision = 18, scale = 6)
    private BigDecimal valorDescontoOferta;

    /** Nome(s) da oferta que deu o desconto, para o cupom. */
    @Column(name = "NOME_OFERTA", length = 150)
    private String nomeOferta;

    @Column(name = "VALOR_ACRESCIMO_ITEM", precision = 18, scale = 6)
    private BigDecimal valorAcrescimoItem;

    /** Parcela de {@link #valorAcrescimoRateio} que é taxa de serviço da conta. */
    @Column(name = "VALOR_TAXA_SERVICO_RATEIO", precision = 18, scale = 6)
    private BigDecimal valorTaxaServicoRateio;

    @Column(name = "VALOR_ACRESCIMO_RATEIO", precision = 18, scale = 6)
    private BigDecimal valorAcrescimoRateio;

    // ====== ISSQN ============================================================
    @Column(name = "TAXA_ISSQN", precision = 18, scale = 6)
    private BigDecimal taxaIssqn;

    @Column(name = "VALOR_ISSQN", precision = 18, scale = 6)
    private BigDecimal valorIssqn;

    // ====== PIS / COFINS =====================================================
    @Column(name = "TAXA_PIS", precision = 18, scale = 6)
    private BigDecimal taxaPis;

    @Column(name = "VALOR_PIS", precision = 18, scale = 6)
    private BigDecimal valorPis;

    @Column(name = "TAXA_COFINS", precision = 18, scale = 6)
    private BigDecimal taxaCofins;

    @Column(name = "VALOR_COFINS", precision = 18, scale = 6)
    private BigDecimal valorCofins;

    // ====== Impostos consolidados (Lei da Transparência) =====================
    @Column(name = "VALOR_IMPOSTO_FEDERAL", precision = 18, scale = 6)
    private BigDecimal valorImpostoFederal;

    @Column(name = "VALOR_IMPOSTO_ESTADUAL", precision = 18, scale = 6)
    private BigDecimal valorImpostoEstadual;

    @Column(name = "VALOR_IMPOSTO_MUNICIPAL", precision = 18, scale = 6)
    private BigDecimal valorImpostoMunicipal;

    // ====== Classificação fiscal =============================================
    @Column(name = "TOTALIZADOR_PARCIAL", length = 10)
    private String totalizadorParcial;

    @Column(name = "CST", length = 3, columnDefinition = "CHAR(3)")
    private String cst;

    @Column(name = "ECF_ICMS_ST", length = 4)
    private String ecfIcmsSt;

    // ====== Flags ============================================================
    @Enumerated(EnumType.STRING)
    @Column(name = "CANCELADO", length = 1, columnDefinition = "CHAR(1)")
    private SimNao cancelado;

    @Enumerated(EnumType.STRING)
    @Column(name = "MOVIMENTA_ESTOQUE", length = 1, columnDefinition = "CHAR(1)")
    private SimNao movimentaEstoque;

    // ====== Auditoria fiscal (PAF-NFC-e) ====================================
    @Column(name = "HASH_REGISTRO", length = 64)
    private String hashRegistro;

    @Column(name = "ID_GERADO_DISPOSITIVO")
    private Integer idGeradoDispositivo;

    @Column(name = "ID_DISPOSITIVO", length = 100)
    private String idDispositivo;

    // ====== Rastreabilidade — item de origem (Fase 1.2) ====================
    /**
     * Vínculo com o item original na conta aberta (quando aplicável).
     * NULL quando item foi bipado direto no caixa.
     * Permite distinguir itens lançados pelo garçom dos bipados pelo caixa.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CONTA_ABERTA_ITEM")
    private ContaAbertaItem contaAbertaItem;

    // ====== Construtores =====================================================
    public PdvVendaDetalhe() {}

    // ====== Helpers de negócio ==============================================
    /** Atalho — true quando o item foi cancelado pelo operador. */
    /** Nome do produto com as opções; itens antigos só têm o valor, sem o texto. */
    public String comOpcoes(String nome) {
        if (textoOpcoes != null) return nome + " (" + textoOpcoes + ")";
        return valorOpcoes != null && valorOpcoes.signum() > 0 ? nome + " (com adicionais)" : nome;
    }

    public boolean estaCancelado() {
        return cancelado == SimNao.S;
    }

    // ====== Getters / Setters ===============================================

    public void setPdvVendaCabecalho(PdvVendaCabecalho c) { this.pdvVendaCabecalho = c; }

    public void setValorUnitario(BigDecimal v) { this.valorUnitario = v; }

    public void setValorTotal(BigDecimal v) { this.valorTotal = v; }

    public void setValorTotalItem(BigDecimal v) { this.valorTotalItem = v; }

    public void setValorBaseIcms(BigDecimal v) { this.valorBaseIcms = v; }

    public void setTaxaIcms(BigDecimal v) { this.taxaIcms = v; }

    public void setValorIcms(BigDecimal v) { this.valorIcms = v; }

    public void setTaxaDesconto(BigDecimal v) { this.taxaDesconto = v; }

    public void setValorDesconto(BigDecimal v) { this.valorDesconto = v; }

    public void setTaxaAcrescimo(BigDecimal v) { this.taxaAcrescimo = v; }

    public void setValorAcrescimo(BigDecimal v) { this.valorAcrescimo = v; }

    public void setValorDescontoItem(BigDecimal v) { this.valorDescontoItem = v; }

    public BigDecimal getValorDescontoOferta() { return valorDescontoOferta; }

    public void setValorDescontoOferta(BigDecimal v) { this.valorDescontoOferta = v; }

    public void setValorDescontoRateio(BigDecimal v) { this.valorDescontoRateio = v; }

    public void setValorAcrescimoItem(BigDecimal v) { this.valorAcrescimoItem = v; }

    public void setValorAcrescimoRateio(BigDecimal v) { this.valorAcrescimoRateio = v; }

    public void setValorTaxaServicoRateio(BigDecimal v) { this.valorTaxaServicoRateio = v; }

    public void setTaxaIssqn(BigDecimal v) { this.taxaIssqn = v; }

    public void setValorIssqn(BigDecimal v) { this.valorIssqn = v; }

    public void setTaxaPis(BigDecimal v) { this.taxaPis = v; }

    public void setValorPis(BigDecimal v) { this.valorPis = v; }

    public void setTaxaCofins(BigDecimal v) { this.taxaCofins = v; }

    public void setValorCofins(BigDecimal v) { this.valorCofins = v; }

    public void setValorImpostoFederal(BigDecimal v) { this.valorImpostoFederal = v; }

    public void setValorImpostoEstadual(BigDecimal v) { this.valorImpostoEstadual = v; }

    public void setValorImpostoMunicipal(BigDecimal v) { this.valorImpostoMunicipal = v; }

    public void setTotalizadorParcial(String s) { this.totalizadorParcial = s; }

    public void setEcfIcmsSt(String s) { this.ecfIcmsSt = s; }

    public void setMovimentaEstoque(SimNao v) { this.movimentaEstoque = v; }

    public void setIdGeradoDispositivo(Integer v) { this.idGeradoDispositivo = v; }

    public void setContaAbertaItem(ContaAbertaItem item) { this.contaAbertaItem = item; }
}
