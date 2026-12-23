package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.DfeManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoRegistroManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import java.time.Instant;

/** Sem o XML do evento. */
public record DfeManifestacaoResponse(
        Long id,
        Long documentoId,
        String chaveAcesso,
        TipoManifestacao tipo,
        String codigoEvento,
        String justificativa,
        SituacaoRegistroManifestacao situacao,
        String protocolo,
        String codigoStatusSefaz,
        String mensagemSefaz,
        Instant dataRegistro,
        Instant dataCriacao) {

    public static DfeManifestacaoResponse de(DfeManifestacao m) {
        return new DfeManifestacaoResponse(m.getId(), m.getDocumentoId(), m.getChaveAcesso(), m.getTipo(), m.getTipo().codigo(),
                m.getJustificativa(), m.getSituacao(), m.getProtocolo(), m.getCodigoStatusSefaz(), m.getMensagemSefaz(),
                m.getDataRegistro(), m.getDataCriacao());
    }
}
