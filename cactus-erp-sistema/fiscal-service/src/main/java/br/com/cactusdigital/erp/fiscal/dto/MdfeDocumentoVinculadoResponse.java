package br.com.cactusdigital.erp.fiscal.dto;

public record MdfeDocumentoVinculadoResponse(
        Long id,
        Long cteCabecalhoId,
        String cteSerie,
        Long cteNumero,
        String cteChaveAcesso,
        Long notaFiscalId,
        String nfeSerie,
        Long nfeNumero,
        String nfeChaveAcesso,
        Integer municipioDescargaCodigoIbge,
        String municipioDescargaNome) {
}
