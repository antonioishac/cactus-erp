package br.com.cactusdigital.erp.loja.dto;

/** Quantas mensalidades a geração criou para a competência. */
public record GerarMensalidadesResponse(String competencia, int geradas) {
}
