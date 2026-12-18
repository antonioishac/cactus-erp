package br.com.cactusdigital.erp.sincronizacao.dto;

/**
 * Dados fiscais do emitente (a loja = {@code Empresa} do cadastro-base) que o PDV precisa para montar a NFC-e.
 * Certificado digital e senha ficam de fora de propósito: segredo não trafega no pull, é instalado em cada terminal.
 */
public record EmitenteSincronizacaoResponse(
        String cnpj,
        String inscricaoEstadual,
        String razaoSocial,
        String nomeFantasia,
        String crt,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String cep,
        Integer codigoIbgeMunicipio,
        String municipio,
        Integer codigoIbgeUf,
        String uf,
        String telefone) {
}
