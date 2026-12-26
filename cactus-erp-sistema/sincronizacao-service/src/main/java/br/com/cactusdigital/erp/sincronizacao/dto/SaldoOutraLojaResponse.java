package br.com.cactusdigital.erp.sincronizacao.dto;

import java.math.BigDecimal;

/** Disponível do produto em outra filial — só quantidade, nunca custo. */
public record SaldoOutraLojaResponse(Long lojaId, String lojaNome, BigDecimal quantidadeDisponivel) {
}
