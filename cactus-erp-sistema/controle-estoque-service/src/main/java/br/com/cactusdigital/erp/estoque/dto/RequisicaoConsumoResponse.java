package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.SituacaoRequisicaoConsumo;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RequisicaoConsumoResponse(Long id, Long depositoId, Long centroCustoId, String centroCustoNome,
        SituacaoRequisicaoConsumo situacao, String observacao, BigDecimal custoTotal, Instant dataCriacao,
        String criadoPor, Instant dataAtendimento, List<Item> itens) {

    public record Item(Long produtoId, BigDecimal quantidade, BigDecimal custoUnitario) {
    }
}
