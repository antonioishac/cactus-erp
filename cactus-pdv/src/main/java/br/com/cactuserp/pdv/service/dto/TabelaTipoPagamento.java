package br.com.cactuserp.pdv.service.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TabelaTipoPagamento {

    private Long id;
    private String tipo;
    private String valor;

    public TabelaTipoPagamento(Long id, String tipo, String valor) {
        this.id = id;
        this.tipo = tipo;
        this.valor = valor;
    }
}
