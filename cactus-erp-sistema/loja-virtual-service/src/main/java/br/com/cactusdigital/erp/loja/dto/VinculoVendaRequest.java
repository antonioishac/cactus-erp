package br.com.cactusdigital.erp.loja.dto;

/** Cadastros do módulo de vendas usados nas vendas da loja. Com algum nulo, o pedido não vira venda. */
public record VinculoVendaRequest(Long vendedorId, Long condicoesPagamentoId, Long notaFiscalTipoId, Long formaPagamentoId) {

    public boolean completo() {
        return vendedorId != null && condicoesPagamentoId != null && notaFiscalTipoId != null && formaPagamentoId != null;
    }
}
