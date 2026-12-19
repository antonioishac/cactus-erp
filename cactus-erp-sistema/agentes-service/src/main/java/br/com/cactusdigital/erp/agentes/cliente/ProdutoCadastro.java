package br.com.cactusdigital.erp.agentes.cliente;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** O pedaço do produto que o agente precisa (o resto da resposta do cadastro é ignorado). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProdutoCadastro(Long id, String nome, String descricaoPdv, String gtin, String codigoInterno,
        String produtoMarcaNome, String produtoUnidadeSigla, String produtoGrupoNome, String produtoSubgrupoNome) {
}
