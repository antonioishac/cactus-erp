package br.com.cactusdigital.erp.loja.dto;

import java.util.List;

public record ImportarProdutosResponse(int importados, List<Ignorado> ignorados) {

    public record Ignorado(Long produtoId, String motivo) {}
}
