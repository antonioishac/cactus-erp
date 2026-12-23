package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

/**
 * Configuração geral da loja (1 linha apenas no banco).
 *
 * <p>Define o tipo de estabelecimento e quais funcionalidades estão
 * habilitadas. No PDV, é apenas consultada (não editada) — o cadastro
 * é responsabilidade do sistema back-office (replicado via mensageria).
 *
 * <h3>Modos de comanda</h3>
 * <ul>
 *   <li><b>F</b> — cliente recebe código FÍSICO (cartão numerado).
 *       Ex: bar onde cliente pega cartão na entrada.</li>
 *   <li><b>V</b> — sistema gera código VIRTUAL automaticamente.
 *       Ex: padaria onde cliente fala o nome e pega depois.</li>
 *   <li><b>A</b> — AMBOS (operador escolhe na hora).</li>
 * </ul>
 *
 * <h3>Dados do emitente (fase 6 — fiscal)</h3>
 * <p>CNPJ/IE/razão social/endereço são os dados obrigatórios da seção
 * {@code [Emitente]} do layout NFCe.INI do ACBr — sem eles não é possível
 * montar um documento fiscal válido. Ver {@code NfceDocumentoBuilder}.
 */
@Entity
@Table(name = "LOJA_CONFIGURACAO")
@Getter
@Setter
public class LojaConfiguracao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_ESTABELECIMENTO", length = 20, nullable = false)
    private TipoEstabelecimento tipoEstabelecimento;

    @Column(name = "CNPJ", length = 14)
    private String cnpj;

    @Column(name = "INSCRICAO_ESTADUAL", length = 20)
    private String inscricaoEstadual;

    @Column(name = "RAZAO_SOCIAL", length = 150)
    private String razaoSocial;

    @Column(name = "NOME_FANTASIA", length = 150)
    private String nomeFantasia;

    /** 1=Simples Nacional | 2=Simples Nacional excesso sublimite | 3=Regime Normal. */
    @Column(name = "CRT", length = 1, columnDefinition = "CHAR(1)")
    private String crt;

    @Column(name = "LOGRADOURO", length = 150)
    private String logradouro;

    @Column(name = "NUMERO", length = 10)
    private String numero;

    @Column(name = "COMPLEMENTO", length = 100)
    private String complemento;

    @Column(name = "BAIRRO", length = 100)
    private String bairro;

    @Column(name = "CEP", length = 8)
    private String cep;

    @Column(name = "CODIGO_IBGE_CIDADE")
    private Long codigoIbgeCidade;

    @Column(name = "CIDADE", length = 100)
    private String cidade;

    @Column(name = "CODIGO_IBGE_UF")
    private Long codigoIbgeUf;

    @Column(name = "UF", length = 2, columnDefinition = "CHAR(2)")
    private String uf;

    @Column(name = "TELEFONE", length = 15)
    private String telefone;

    @Column(name = "PERMITE_MESAS", length = 1, nullable = false)
    private String permiteMesas;

    @Column(name = "PERMITE_COMANDAS", length = 1, nullable = false)
    private String permiteComandas;

    @Column(name = "PERMITE_DELIVERY", length = 1, nullable = false)
    private String permiteDelivery;

    /** F=Físico, V=Virtual, A=Ambos */
    @Column(name = "MODO_COMANDA", length = 1, nullable = false)
    private String modoComanda;

    @Column(name = "PERMITE_MESA_AVULSA", length = 1, nullable = false)
    private String permiteMesaAvulsa;

    /** Percentual padrão da taxa de serviço (gorjeta do garçom), ex.: 10.0000. */
    @Column(name = "TAXA_SERVICO_PERCENTUAL", precision = 7, scale = 4, nullable = false)
    private java.math.BigDecimal taxaServicoPercentual = new java.math.BigDecimal("10");

    /** S = a conta nova já nasce cobrando taxa de serviço (o garçom pode desligar por conta). */
    @Column(name = "TAXA_SERVICO_PADRAO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private String taxaServicoPadrao = "S";

    public java.math.BigDecimal getTaxaServicoPercentual() { return taxaServicoPercentual; }
    public void setTaxaServicoPercentual(java.math.BigDecimal v) { this.taxaServicoPercentual = v; }
    public boolean isTaxaServicoPadrao() { return "S".equals(taxaServicoPadrao); }
    public void setTaxaServicoPadrao(String v) { this.taxaServicoPadrao = v; }

    public LojaConfiguracao() {}

    // ====== Helpers booleanos ======
    public boolean isPermiteMesas() { return "S".equals(permiteMesas); }
    public boolean isPermiteComandas() { return "S".equals(permiteComandas); }
    public boolean isPermiteDelivery() { return "S".equals(permiteDelivery); }
    public boolean isPermiteMesaAvulsa() { return "S".equals(permiteMesaAvulsa); }
    public boolean isComandaFisica() { return "F".equals(modoComanda) || "A".equals(modoComanda); }
    public boolean isComandaVirtual() { return "V".equals(modoComanda) || "A".equals(modoComanda); }

    // ====== Getters / Setters ======

    public void setTipoEstabelecimento(TipoEstabelecimento v) { this.tipoEstabelecimento = v; }

    public void setCnpj(String v) { this.cnpj = v; }

    public void setInscricaoEstadual(String v) { this.inscricaoEstadual = v; }

    public void setRazaoSocial(String v) { this.razaoSocial = v; }

    public void setNomeFantasia(String v) { this.nomeFantasia = v; }

    public void setCrt(String v) { this.crt = v; }

    public void setLogradouro(String v) { this.logradouro = v; }

    public void setNumero(String v) { this.numero = v; }

    public void setComplemento(String v) { this.complemento = v; }

    public void setBairro(String v) { this.bairro = v; }

    public void setCep(String v) { this.cep = v; }

    public void setCodigoIbgeCidade(Long v) { this.codigoIbgeCidade = v; }

    public void setCidade(String v) { this.cidade = v; }

    public void setCodigoIbgeUf(Long v) { this.codigoIbgeUf = v; }

    public void setUf(String v) { this.uf = v; }

    public void setTelefone(String v) { this.telefone = v; }

    public void setPermiteMesas(String v) { this.permiteMesas = v; }

    public void setPermiteComandas(String v) { this.permiteComandas = v; }

    public void setPermiteDelivery(String v) { this.permiteDelivery = v; }

    public void setModoComanda(String v) { this.modoComanda = v; }

    public void setPermiteMesaAvulsa(String v) { this.permiteMesaAvulsa = v; }
}
