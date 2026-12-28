package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;

public record NumeroUsado(String modelo, String serie, Long numero, SituacaoNotaFiscal situacao, Long notaId) {
}
