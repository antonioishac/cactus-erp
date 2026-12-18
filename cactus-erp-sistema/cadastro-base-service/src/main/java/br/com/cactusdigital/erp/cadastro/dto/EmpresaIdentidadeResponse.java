package br.com.cactusdigital.erp.cadastro.dto;

/** Identidade da empresa para cabeçalho de relatório. Mesmo formato lido por {@code common.report.EmpresaIdentidade}. */
public record EmpresaIdentidadeResponse(
        String razaoSocial,
        String nomeFantasia,
        String cnpj,
        String inscricaoEstadual,
        String endereco,
        String telefone,
        String email,
        String site,
        String logoBase64,
        String logoContentType) {
}
