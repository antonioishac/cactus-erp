package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

/** Material de uma ordem ainda planejada: o necessário frente ao saldo livre do depósito de insumos. */
public record DisponibilidadeResponse(Long produtoId, BigDecimal necessario, BigDecimal disponivel, BigDecimal falta) {
}
