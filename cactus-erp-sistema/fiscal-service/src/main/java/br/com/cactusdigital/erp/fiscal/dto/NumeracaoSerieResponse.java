package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.util.List;

public record NumeracaoSerieResponse(String modelo, String serie, long primeiro, long ultimo, List<Faixa> buracos,
        List<NumeroPendente> pendentes) {

    public record Faixa(long inicial, long ultimo) {
    }

    public record NumeroPendente(long numero, SituacaoNotaFiscal situacao, Long notaId) {
    }
}
