package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ApontamentoResponse(Long id, BigDecimal quantidadeBoa, BigDecimal quantidadeRefugo, String motivoRefugo,
        BigDecimal custoMaterial, boolean custoCompleto, SituacaoApontamento situacao, String mensagem,
        Instant dataCriacao, String criadoPor, List<Consumo> consumos, String avisoContabil,
        BigDecimal custoOperacao, String lote, java.time.LocalDate validade,
        List<Coproduto> coprodutos) {

    public record Coproduto(Long produtoId, BigDecimal quantidade, BigDecimal percentualCusto, BigDecimal custoUnitario) {
    }

    public record Consumo(Long produtoId, BigDecimal quantidade, BigDecimal custoUnitario, String lotes) {
    }
}
