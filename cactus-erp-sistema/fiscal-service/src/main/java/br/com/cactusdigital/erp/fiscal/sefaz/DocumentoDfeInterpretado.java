package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import java.math.BigDecimal;
import java.time.Instant;

/** Campos úteis extraídos de um documento da distribuição DF-e. Nulos quando o leiaute daquele documento não os traz. */
public record DocumentoDfeInterpretado(
        Natureza natureza,
        String chaveAcesso,
        String cnpjEmitente,
        String nomeEmitente,
        String inscricaoEstadual,
        Instant dataEmissao,
        BigDecimal valorTotal,
        SituacaoNfeRecebida situacaoNfe,
        String protocolo,
        String tipoEvento,
        Short sequenciaEvento,
        String descricaoEvento,
        Instant dataEvento) {

    public enum Natureza {
        /** resNFe */
        RESUMO_NFE,
        /** nfeProc (procNFe) */
        NFE_COMPLETA,
        /** resEvento */
        RESUMO_EVENTO,
        /** procEventoNFe */
        EVENTO_COMPLETO;

        public boolean evento() {
            return this == RESUMO_EVENTO || this == EVENTO_COMPLETO;
        }
    }
}
