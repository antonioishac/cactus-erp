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
}
