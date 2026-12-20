package br.com.cactusdigital.erp.loja.dto;

public record PersonalizacaoResponse(
        String corPrimaria,
        String corSecundaria,
        String corDestaque,
        String slogan,
        String textoAnuncio,
        String sobre,
        String whatsapp,
        String instagram,
        String facebook,
        String textoRodape) {
}
