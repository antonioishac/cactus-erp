package br.com.cactusdigital.erp.compras.dto;

import br.com.cactusdigital.erp.compras.entity.DeParaFornecedorProduto;
import java.math.BigDecimal;

public record DeParaResponse(Long id, Long fornecedorId, String codigoFornecedor, String unidadeFornecedor, String gtin,
        Long produtoId, BigDecimal fatorConversao) {

    public static DeParaResponse de(DeParaFornecedorProduto d) {
        return new DeParaResponse(d.getId(), d.getFornecedorId(), d.getCodigoFornecedor(), d.getUnidadeFornecedor(),
                d.getGtin(), d.getProdutoId(), d.getFatorConversao());
    }
}
