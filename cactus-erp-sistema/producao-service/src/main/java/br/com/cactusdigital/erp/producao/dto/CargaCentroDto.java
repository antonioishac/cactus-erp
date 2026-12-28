package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

/** Horas ainda por fazer no centro (ordens abertas) e quantos dias de capacidade elas ocupam. */
public record CargaCentroDto(Long centroId, BigDecimal horasPendentes, BigDecimal diasDeCarga) {
}
