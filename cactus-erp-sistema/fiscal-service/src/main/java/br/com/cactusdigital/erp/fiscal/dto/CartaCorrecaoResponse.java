package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.SituacaoCartaCorrecao;
import java.time.Instant;

/** Sem o XML (baixado à parte). */
public record CartaCorrecaoResponse(
        Long id,
        Long notaFiscalId,
        Short sequencia,
        String texto,
        SituacaoCartaCorrecao situacao,
        String protocolo,
        String codigoStatusSefaz,
        String mensagemSefaz,
        Instant dataRegistro,
        Instant dataCriacao,
        OrientacaoSefaz orientacao) {
}
