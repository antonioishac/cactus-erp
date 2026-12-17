package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.TipoCupom;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PromocaoVitrineResponse(TipoCupom tipo, BigDecimal valor, BigDecimal valorMinimo, LocalDate validoAte, Long categoriaLojaId, Long produtoLojaId,
        String escopoNome) {}
