package br.com.cactusdigital.erp.common.report;

/** Dados de cabeçalho de relatório da empresa da sessão. Espelha {@code EmpresaIdentidadeResponse} do cadastro-base. */
public record EmpresaIdentidade(String razaoSocial, String nomeFantasia, String cnpj, String inscricaoEstadual,
        String endereco, String telefone, String email, String site, String logoBase64, String logoContentType) {
}
