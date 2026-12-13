package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import java.math.BigDecimal;

public record RegraPartidaResponse(
        Long id,
        int ordem,
        TipoPartida tipoPartida,
        Long contaId,
        String contaCodigo,
        String contaNome,
        Long centroCustoId,
        String centroCustoNome,
        BaseValorPartida baseValor,
        BigDecimal percentual) {
}
