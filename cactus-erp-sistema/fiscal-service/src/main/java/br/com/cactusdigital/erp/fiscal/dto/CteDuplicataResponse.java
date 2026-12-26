package br.com.cactusdigital.erp.fiscal.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CteDuplicataResponse(Long id, String numero, LocalDate dataVencimento, BigDecimal valor) {
}
