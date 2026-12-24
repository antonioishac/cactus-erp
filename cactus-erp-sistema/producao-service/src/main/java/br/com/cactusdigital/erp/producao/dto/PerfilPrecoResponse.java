package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import java.math.BigDecimal;

public record PerfilPrecoResponse(Long id, Long empresaId, String nome, BigDecimal impostosPercentual,
        BigDecimal taxasPercentual, BigDecimal despesasPercentual, BigDecimal lucroPercentual, Situacao situacao) {
}
