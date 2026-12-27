package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.SituacaoConsignacao;
import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import java.math.BigDecimal;

public record ConsignacaoResponse(Long id, TipoConsignacao tipo, Long produtoId, Long depositoId, String parceiroNome,
        BigDecimal quantidade, BigDecimal quantidadeDevolvida, BigDecimal quantidadeAcertada, BigDecimal quantidadePendente,
        BigDecimal valorUnitario, SituacaoConsignacao situacao) {
}
