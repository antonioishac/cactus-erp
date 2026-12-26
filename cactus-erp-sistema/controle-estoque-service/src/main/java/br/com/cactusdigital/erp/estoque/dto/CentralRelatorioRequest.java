package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.common.report.ConsultaRelatorio;
import java.time.LocalDate;

/** {@code consulta} = colunas, agrupamento, ordem e filtros; o restante é filtrado no banco. */
public record CentralRelatorioRequest(LocalDate dataInicio, LocalDate dataFim, Long depositoId, Long produtoId,
        ConsultaRelatorio consulta, Integer pagina, Integer tamanho) {
}
