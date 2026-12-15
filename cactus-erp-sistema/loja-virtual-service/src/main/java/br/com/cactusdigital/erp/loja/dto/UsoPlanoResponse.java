package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;

/** Quanto do plano a loja já usou; {@code limiteProdutos} nulo = sem limite. */
public record UsoPlanoResponse(PlanoAssinatura plano, Long limiteProdutos, long produtos) {
}
