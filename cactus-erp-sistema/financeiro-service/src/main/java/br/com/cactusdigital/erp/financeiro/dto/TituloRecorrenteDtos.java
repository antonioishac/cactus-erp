package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.YearMonth;

public final class TituloRecorrenteDtos {

    private TituloRecorrenteDtos() {
    }

    public record Request(
            @NotNull Long empresaId,
            @NotNull TipoTituloRelatorio tipo,
            @NotNull Long pessoaId,
            @NotNull Long naturezaFinanceiraId,
            @NotNull Long tipoDocumentoId,
            @NotBlank @Size(max = 250) String descricao,
            @NotNull @DecimalMin("0.000001") BigDecimal valor,
            @Min(1) @Max(31) int diaVencimento,
            @NotNull YearMonth inicio,
            YearMonth fim,
            boolean ativo) {
    }

    public record Response(Long id, TipoTituloRelatorio tipo, Long pessoaId, Long naturezaFinanceiraId,
            Long tipoDocumentoId, String descricao, BigDecimal valor, int diaVencimento, YearMonth inicio,
            YearMonth fim, boolean ativo) {
    }

    public record GerarRequest(@NotNull Long empresaId, @NotNull YearMonth competencia) {
    }

    public record GerarResponse(int gerados, int jaExistentes) {
    }
}
