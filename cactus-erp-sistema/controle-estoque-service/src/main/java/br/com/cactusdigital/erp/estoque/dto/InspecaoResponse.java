package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** {@code instrucoes} vem do plano atual do produto. */
public record InspecaoResponse(Long id, Long produtoId, String produtoNome, Long depositoId, OrigemMovimentoEstoque origemTipo,
        Long origemId, BigDecimal quantidade, SituacaoInspecao situacao, String instrucoes, List<String> itensChecklist,
        BigDecimal quantidadeAmostra, String resultadoChecklist, String parecer,
        Instant dataCriacao, Instant dataDecisao) {
}
