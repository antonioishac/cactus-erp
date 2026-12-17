package br.com.cactuserp.pdv.service.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TipoPagamentoDTO {

    private Long id;

    private String codigo;

    private String descricao;

    // S=SIM | N=NAO
    private String tef;

    // S=SIM | N=NAO
    private String imprimeVinculado;

    // S=SIM | N=NAO
    private String permiteTroco;

    // 1=TEFDial | 2=TECBAN | 3=TEFHiperlink | N=Não
    private String tefTipoGp;

    // S=SIM | N=NAO
    private String geraParcelas;

    private String codigoPagamentoNfce;

    private String icone;
}
