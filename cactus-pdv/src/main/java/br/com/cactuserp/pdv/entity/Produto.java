package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "PRODUTO")
@Getter
@Setter
public class Produto {

    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "ID_PRODUTO_UNIDADE")
    private Long produtoUnidade;

    @Column(name = "ID_TRIBUT_GRUPO_TRIBUTARIO")
    private Long grupoTributario;

    @Column(name = "ID_PRODUTO_TIPO")
    private Long produtoTipo;

    @Column(name = "ID_PRODUTO_SUBGRUPO")
    private Long produtoSubgrupo;

    @Column(name = "GTIN", length = 14)
    private String gtin;

    @Column(name = "CODIGO_INTERNO", length = 50)
    private String codigoInterno;

    @Column(name = "NOME", length = 100)
    private String nome;

    @Column(name = "DESCRICAO", length = 250)
    private String descricao;

    @Column(name = "DESCRICAO_PDV", length = 30)
    private String descricaoPdv;

    @Column(name = "VALOR_COMPRA")
    private BigDecimal valorCompra;

    @Column(name = "VALOR_VENDA")
    private BigDecimal valorVenda;

    @Column(name = "QUANTIDADE_ESTOQUE")
    private BigDecimal quantidadeEstoque;

    @Column(name = "ESTOQUE_MINIMO")
    private BigDecimal estoqueMinimo;

    @Column(name = "ESTOQUE_MAXIMO")
    private BigDecimal estoqueMaximo;

    @Column(name = "CODIGO_NCM", length = 8)
    private String codigoNcm;

    // A=ARREDONDAMENTO | T=TRUNCAMENTO
    @Column(name = "IAT", length = 1)
    private String iat;

    // P=PROPRIO | T=TERCEIRO
    @Column(name = "IPPT", length = 1)
    private String ippt;

    // S = exige conferência de idade pelo atendente (bebida alcoólica, tabaco); vem do ERP
    @Column(name = "EXIGE_VERIFICACAO_IDADE", length = 1, nullable = false)
    private String exigeVerificacaoIdade = "N";

    public boolean exigeVerificacaoIdade() {
        return "S".equals(exigeVerificacaoIdade);
    }

    // Reforma Tributária (IBS/CBS): CST e cClassTrib padrão do produto, vindos do ERP (nulos = sem classificação)
    @Column(name = "CST_IBS_CBS", length = 3, columnDefinition = "CHAR(3)")
    private String cstIbsCbs;

    @Column(name = "CLASSIFICACAO_IBS_CBS", length = 6, columnDefinition = "CHAR(6)")
    private String classificacaoIbsCbs;

    // pRedAliq do cClassTrib (só CST 200)
    @Column(name = "PERC_REDUCAO_IBS", precision = 7, scale = 4)
    private BigDecimal percReducaoIbs;

    @Column(name = "PERC_REDUCAO_CBS", precision = 7, scale = 4)
    private BigDecimal percReducaoCbs;

    @Column(name = "TIPO_ITEM_SPED", length = 2)
    private String tipoItemSped;

    @Column(name = "TAXA_IPI")
    private BigDecimal taxaIpi;

    @Column(name = "TAXA_ISSQN")
    private BigDecimal taxaIssqn;

    @Column(name = "TAXA_PIS")
    private BigDecimal taxaPis;

    @Column(name = "TAXA_COFINS")
    private BigDecimal taxaCofins;

    @Column(name = "TAXA_ICMS")
    private BigDecimal taxaIcms;

    @Column(name = "CST", length = 3)
    private String cst;

    @Column(name = "CSOSN", length = 4)
    private String csosn;

    @Column(name = "TOTALIZADOR_PARCIAL", length = 10)
    private String totalizadorParcial;

    @Column(name = "CODIGO_BALANCA")
    private Integer codigoBalanca;

    @Column(name = "PAF_P_ST", length = 1)
    private String pafPst;

    @Column(name = "HASH_REGISTRO", length = 32)
    private String hashRegistro;

    @Column(name = "VALOR_CUSTO")
    private BigDecimal valorCusto;

    // A=ATIVO I=INATIVO
    @Column(name = "SITUACAO", length = 1)
    private String situacao;

    @Column(name = "CODIGO_CEST", length = 7)
    private String codigoCest;
}
