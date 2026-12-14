package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import java.math.BigDecimal;

public record PagamentoResponse(
        Long id,
        Long pedidoId,
        String gateway,
        String referenciaExterna,
        FormaPagamentoLoja formaPagamento,
        BigDecimal valor,
        SituacaoPagamento situacao,
        String codigoPagamento) {
}
