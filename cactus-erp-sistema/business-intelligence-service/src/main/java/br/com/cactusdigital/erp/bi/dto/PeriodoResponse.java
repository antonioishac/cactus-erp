package br.com.cactusdigital.erp.bi.dto;

import br.com.cactusdigital.erp.bi.exception.BiErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Intervalo fechado de datas {@code [inicio, fim]}. */
public record PeriodoResponse(LocalDate inicio, LocalDate fim) {

    public static PeriodoResponse validado(LocalDate inicio, LocalDate fim) {
        if (fim.isBefore(inicio)) {
            throw new BusinessException(BiErrorCode.PERIODO_INVALIDO);
        }
        return new PeriodoResponse(inicio, fim);
    }

    /** Período imediatamente anterior, de mesma duração (termina um dia antes deste começar). */
    public PeriodoResponse anterior() {
        long dias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        return new PeriodoResponse(inicio.minusDays(dias), inicio.minusDays(1));
    }
}
