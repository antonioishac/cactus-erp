package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "PDV_TIPO_PAGAMENTO")
@Getter
@Setter
public class TipoPagamento {

    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "CODIGO", length = 3)
    private String codigo;

    @Column(name = "DESCRICAO", length = 20)
    private String descricao;

    // S=SIM | N=NAO
    @Column(name = "TEF", length = 1)
    private String tef;

    // S=SIM | N=NAO
    @Column(name = "IMPRIME_VINCULADO", length = 1)
    private String imprimeVinculado;

    // S=SIM | N=NAO
    @Column(name = "PERMITE_TROCO", length = 1)
    private String permiteTroco;

    // 1=TEFDial | 2=TECBAN | 3=TEFHiperlink | N=Não
    @Column(name = "TEF_TIPO_GP", length = 1)
    private String tefTipoGp;

    // S=SIM | N=NAO
    @Column(name = "GERA_PARCELAS", length = 1)
    private String geraParcelas;

    @Column(name = "CODIGO_PAGAMENTO_NFCE", length = 2)
    private String codigoPagamentoNfce;

    @Column(name = "ICONE", length = 50)
    private String icone;

    /**
     * Dinheiro, de qualquer origem do cadastro: o banco antigo do PDV usa o código "001", mas a forma que chega do
     * ERP traz o código dele (ex.: "01"). O que não muda é o código de pagamento da NFC-e (tPag "01" = dinheiro).
     */
    public boolean ehDinheiro() {
        return "001".equals(codigo) || "01".equals(codigoPagamentoNfce);
    }

    /** Fiado / crédito da loja: código "010" do banco antigo ou tPag "05" (crédito loja) da NFC-e. */
    public boolean ehFiado() {
        return "010".equals(codigo) || "05".equals(codigoPagamentoNfce);
    }
}
