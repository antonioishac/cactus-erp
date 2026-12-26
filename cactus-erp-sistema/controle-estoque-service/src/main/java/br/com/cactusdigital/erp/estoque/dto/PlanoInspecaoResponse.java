package br.com.cactusdigital.erp.estoque.dto;

public record PlanoInspecaoResponse(Long id, Long produtoId, String produtoNome, String instrucoes,
        boolean inspecionarProducao, boolean inspecionarCompra, boolean ativo) {
}
