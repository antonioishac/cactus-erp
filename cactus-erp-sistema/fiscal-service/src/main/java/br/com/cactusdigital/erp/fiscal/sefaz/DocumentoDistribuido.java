package br.com.cactusdigital.erp.fiscal.sefaz;

/** Um {@code docZip} da distribuição DF-e já descompactado (GZip+Base64): NSU, schema ({@code resNFe_v1.01.xsd}...) e XML. */
public record DocumentoDistribuido(String nsu, String schema, String xml) {
}
