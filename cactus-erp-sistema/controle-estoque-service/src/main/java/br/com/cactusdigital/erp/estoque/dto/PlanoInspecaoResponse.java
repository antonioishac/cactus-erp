package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record PlanoInspecaoResponse(Long id, Long produtoId, String produtoNome, String instrucoes,
        boolean inspecionarProducao, boolean inspecionarCompra, boolean ativo,
        BigDecimal amostraPercentual, boolean exigirChecklist) {
}
