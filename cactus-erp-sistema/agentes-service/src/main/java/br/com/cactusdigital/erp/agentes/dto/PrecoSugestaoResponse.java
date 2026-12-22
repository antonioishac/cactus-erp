package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.PrecoSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import java.math.BigDecimal;
import java.time.Instant;

public record PrecoSugestaoResponse(
        Long id,
        Long produtoId,
        String produtoNome,
        Motivo tipo,
        BigDecimal custoEfetivo,
        BigDecimal precoAtual,
        BigDecimal precoSugerido,
        BigDecimal margemAtual,
        BigDecimal margemSugerida,
        BigDecimal quantidadeParada,
        String justificativa,
        String comentarioModelo,
        SituacaoSugestao situacao,
        String decididoPor,
        Instant decididoEm,
        String motivo,
        String erroAplicacao) {

    public static PrecoSugestaoResponse de(PrecoSugestao s) {
        return new PrecoSugestaoResponse(s.getId(), s.getProdutoId(), s.getProdutoNome(), s.getTipo(), s.getCustoEfetivo(),
                s.getPrecoAtual(), s.getPrecoSugerido(), s.getMargemAtual(), s.getMargemSugerida(), s.getQuantidadeParada(),
                s.getJustificativa(), s.getComentarioModelo(), s.getSituacao(), s.getDecididoPor(), s.getDecididoEm(),
                s.getMotivo(), s.getErroAplicacao());
    }
}
