package br.com.cactusdigital.erp.fiscal.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Parcela do grupo {@code cobr/dup} da NF-e: não é persistida na nota, o XML autorizado é o registro. */
public record DuplicataNfe(String numero, LocalDate vencimento, BigDecimal valor) {
}
