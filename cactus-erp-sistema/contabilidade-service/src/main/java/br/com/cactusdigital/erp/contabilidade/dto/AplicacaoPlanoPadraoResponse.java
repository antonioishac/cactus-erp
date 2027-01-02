package br.com.cactusdigital.erp.contabilidade.dto;

import java.util.List;

/** Resultado de aplicar o modelo: o que foi criado e o que ficou como estava. */
public record AplicacaoPlanoPadraoResponse(int contasCriadas, int contasExistentes, int regrasCriadas, int regrasMantidas,
        List<String> avisos) {
}
