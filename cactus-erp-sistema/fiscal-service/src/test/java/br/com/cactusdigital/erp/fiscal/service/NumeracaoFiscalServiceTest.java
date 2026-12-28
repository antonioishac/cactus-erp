package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.fiscal.dto.NumeracaoSerieResponse.Faixa;
import br.com.cactusdigital.erp.fiscal.dto.NumeroUsado;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NumeracaoFiscalServiceTest {

    private static NumeroUsado nota(long numero, SituacaoNotaFiscal situacao) {
        return new NumeroUsado("55", "1", numero, situacao, numero);
    }

    @Test
    void buracosDescontamInutilizadosEReaproveitadoNaoFicaPendente() {
        var series = NumeracaoFiscalService.calcular(
                List.of(nota(1, SituacaoNotaFiscal.AUTORIZADA), nota(3, SituacaoNotaFiscal.REJEITADA),
                        nota(3, SituacaoNotaFiscal.AUTORIZADA), nota(9, SituacaoNotaFiscal.ERRO)),
                List.of(new NumeracaoFiscalService.Inutilizada("55", "1", 5, 6)));

        assertThat(series).singleElement().satisfies(s -> {
            assertThat(s.buracos()).containsExactly(new Faixa(2, 2), new Faixa(4, 4), new Faixa(7, 8));
            assertThat(s.pendentes()).extracting(p -> p.numero()).containsExactly(9L);
        });
    }
}
