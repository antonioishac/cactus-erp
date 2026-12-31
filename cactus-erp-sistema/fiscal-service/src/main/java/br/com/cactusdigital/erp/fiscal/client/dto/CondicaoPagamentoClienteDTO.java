package br.com.cactusdigital.erp.fiscal.client.dto;

import java.util.List;

/** Subconjunto do {@code VendaCondicoesPagamentoResponse} do vendas-service usado nas duplicatas da NF-e. */
public record CondicaoPagamentoClienteDTO(Long id, List<Parcela> parcelas) {

    public record Parcela(Integer parcela, Integer dias) {
    }
}
