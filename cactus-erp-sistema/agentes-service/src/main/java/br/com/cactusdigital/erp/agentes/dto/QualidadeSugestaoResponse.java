package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.QualidadeSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Campo;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;
import java.time.Instant;

public record QualidadeSugestaoResponse(
        Long id,
        Long produtoId,
        String produtoNome,
        ProblemaQualidade tipo,
        Campo campo,
        String valorAtual,
        String valorSugerido,
        Origem origem,
        String relacionados,
        String justificativa,
        boolean aplicavel,
        SituacaoSugestao situacao,
        String decididoPor,
        Instant decididoEm,
        String motivo,
        String erroAplicacao) {

    public static QualidadeSugestaoResponse de(QualidadeSugestao s) {
        return new QualidadeSugestaoResponse(s.getId(), s.getProdutoId(), s.getProdutoNome(), s.getTipo(), s.getCampo(),
                s.getValorAtual(), s.getValorSugerido(), s.getOrigem(), s.getRelacionados(), s.getJustificativa(), s.aplicavel(),
                s.getSituacao(), s.getDecididoPor(), s.getDecididoEm(), s.getMotivo(), s.getErroAplicacao());
    }
}
