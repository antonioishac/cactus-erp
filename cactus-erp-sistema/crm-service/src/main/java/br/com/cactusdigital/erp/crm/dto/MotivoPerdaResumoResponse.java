package br.com.cactusdigital.erp.crm.dto;

import br.com.cactusdigital.erp.crm.entity.CategoriaPerda;
import java.math.BigDecimal;

public record MotivoPerdaResumoResponse(CategoriaPerda categoria, long quantidade, BigDecimal valorTotal) {
}
