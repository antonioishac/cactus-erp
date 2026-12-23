package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import java.util.List;

public record ProdutoLojaResponse(
        Long id,
        Long lojaId,
        Long categoriaLojaId,
        String categoriaLojaNome,
        String nome,
        String descricao,
        String marca,
        java.math.BigDecimal pesoKg,
        java.math.BigDecimal comprimentoCm,
        java.math.BigDecimal larguraCm,
        java.math.BigDecimal alturaCm,
        Situacao situacao,
        List<VarianteProdutoLojaResponse> variantes) {
}
