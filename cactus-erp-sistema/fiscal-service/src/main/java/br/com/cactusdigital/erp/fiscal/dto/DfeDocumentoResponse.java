package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import br.com.cactusdigital.erp.fiscal.entity.TipoConteudoDfe;
import java.math.BigDecimal;
import java.time.Instant;

/** NF-e recebida pela distribuição DF-e, sem o XML (baixado à parte). */
public record DfeDocumentoResponse(
        Long id,
        Long empresaId,
        AmbienteFiscal ambiente,
        String chaveAcesso,
        String nsu,
        TipoConteudoDfe tipoConteudo,
        String cnpjEmitente,
        String nomeEmitente,
        String inscricaoEstadual,
        Instant dataEmissao,
        BigDecimal valorTotal,
        SituacaoNfeRecebida situacaoNfe,
        String protocolo,
        SituacaoManifestacaoDfe situacaoManifestacao,
        Instant dataCriacao) {
}
