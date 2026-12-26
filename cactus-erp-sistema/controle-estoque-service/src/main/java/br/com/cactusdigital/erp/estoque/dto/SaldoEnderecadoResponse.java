package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.util.List;

public record SaldoEnderecadoResponse(List<SaldoEnderecoResponse> enderecos, BigDecimal semEndereco) {
}
