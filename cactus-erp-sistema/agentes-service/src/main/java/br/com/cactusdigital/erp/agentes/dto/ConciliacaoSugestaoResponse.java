package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.ConciliacaoSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ConciliacaoSugestaoResponse(
        Long id,
        Long contaBancariaId,
        Long extratoItemId,
        Long movimentoId,
        LocalDate dataExtrato,
        String historicoExtrato,
        BigDecimal valorExtrato,
        LocalDate dataMovimento,
        String historicoMovimento,
        BigDecimal valorMovimento,
        BigDecimal pontuacao,
        BigDecimal pontuacaoValor,
        BigDecimal pontuacaoData,
        BigDecimal pontuacaoTexto,
        String justificativa,
        boolean desempateModelo,
        SituacaoSugestao situacao,
        String decididoPor,
        Instant decididoEm,
        String motivo,
        String erroAplicacao) {

    public static ConciliacaoSugestaoResponse de(ConciliacaoSugestao s) {
        return new ConciliacaoSugestaoResponse(s.getId(), s.getContaBancariaId(), s.getExtratoItemId(), s.getMovimentoId(),
                s.getDataExtrato(), s.getHistoricoExtrato(), s.getValorExtrato(), s.getDataMovimento(), s.getHistoricoMovimento(),
                s.getValorMovimento(), s.getPontuacao(), s.getPontuacaoValor(), s.getPontuacaoData(), s.getPontuacaoTexto(),
                s.getJustificativa(), s.isDesempateModelo(), s.getSituacao(), s.getDecididoPor(), s.getDecididoEm(), s.getMotivo(),
                s.getErroAplicacao());
    }
}
