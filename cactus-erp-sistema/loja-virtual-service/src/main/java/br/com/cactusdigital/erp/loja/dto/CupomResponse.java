package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.TipoCupom;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CupomResponse(
        Long id,
        Long lojaId,
        String codigo,
        TipoCupom tipo,
        BigDecimal valor,
        BigDecimal valorMinimo,
        LocalDate validoAte,
        Integer usosMaximos,
        int usosRealizados,
        Situacao situacao,
        boolean automatico,
        Long categoriaLojaId,
        Long produtoLojaId) {
}
