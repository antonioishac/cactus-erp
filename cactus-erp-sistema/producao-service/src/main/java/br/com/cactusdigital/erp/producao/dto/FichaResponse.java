package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Na listagem {@code itens} vem nulo (evita N+1). */
public record FichaResponse(Long id, Long empresaId, Long produtoId, int versao, String descricao, TipoFicha tipo,
        BigDecimal rendimento, String unidade, LocalDate vigenciaInicio, LocalDate vigenciaFim, String observacao,
        Situacao situacao, List<FichaItemResponse> itens, Instant dataAtualizacao,
        List<OperacaoDto> operacoes) {
}
